package com.aiot.home.service.impl;

import com.aiot.common.api.ResultCode;
import com.aiot.common.security.jwt.AiotJwtService;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.tenant.TenantContext;
import com.aiot.home.client.TenantProvisionClient;
import com.aiot.home.dto.ChangePasswordReq;
import com.aiot.home.dto.LoginReq;
import com.aiot.home.dto.LoginResp;
import com.aiot.home.dto.RegisterReq;
import com.aiot.home.dto.UserUpdateReq;
import com.aiot.home.dto.UserProfileResp;
import com.aiot.home.dto.UserDataExportResp;
import com.aiot.home.entity.User;
import com.aiot.home.repository.UserRepository;
import com.aiot.home.service.UserService;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

@Service
public class UserServiceImpl implements UserService {

    private static final BCryptPasswordEncoder PASSWORD_ENCODER = new BCryptPasswordEncoder();

    /** Implements [P0-D] 匿名化后占位昵称（不含任何 PII）。 */
    private static final String ANON_NICKNAME = "已注销用户";

    @Autowired
    private UserRepository userRepository;

    /** Implements [P0-D] 数据驻留区域标识（配置优先，默认 cn）；供可携带导出披露数据本地化归属。 */
    @Value("${aiot.compliance.data-residency.region:cn}")
    private String dataResidencyRegion = "cn";

    @Autowired
    private AiotJwtService jwtService;

    @Autowired
    private TenantProvisionClient tenantProvisionClient;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LoginResp login(LoginReq req) {
        // 查找用户
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(User::getPhone, req.getPhone());
        User user = userRepository.selectOne(wrapper);

        if (user == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "用户不存在");
        }

        // 优先使用 BCrypt 校验；若是历史 MD5 账号，登录成功后自动升级为 BCrypt
        String rawPassword = req.getPassword();
        boolean passwordMatched;
        if (user.getPassword() != null && user.getPassword().startsWith("$2")) {
            passwordMatched = PASSWORD_ENCODER.matches(rawPassword, user.getPassword());
        } else {
            String md5Password = DigestUtils.md5DigestAsHex(rawPassword.getBytes(StandardCharsets.UTF_8));
            passwordMatched = md5Password.equals(user.getPassword());
            if (passwordMatched) {
                user.setPassword(PASSWORD_ENCODER.encode(rawPassword));
                userRepository.updateById(user);
            }
        }

        if (!passwordMatched) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "密码错误");
        }

        // 生成 Token（Implements [D4/W2.4]：token 携带用户所属租户，供下游租户隔离）
        String globalUserId = resolveGlobalUserId(user);
        String tenantId = resolveTenantId(user);
        String token = jwtService.issueUserToken(user.getId(), globalUserId, user.getPhone(), tenantId);

        LoginResp resp = new LoginResp();
        resp.setToken(token);
        resp.setUserId(user.getId());
        resp.setGlobalUserId(globalUserId);
        resp.setNickname(user.getNickname());
        return resp;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void register(RegisterReq req) {
        // 检查手机号是否已注册（phone 为全局账号语义，跨租户唯一）
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(User::getPhone, req.getPhone());
        if (userRepository.selectCount(wrapper) > 0) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "手机号已被注册");
        }

        String generatedId = IdWorker.getIdStr();

        // Implements [T3/P2]：注册写入真实 tenant_id（加入已有租户或新建个人租户），
        // 消除 user_info.tenant_id 默认硬编码 'platform'。
        String tenantId = tenantProvisionClient.provision(generatedId, req.getNickname(), req.getTenantId());

        userRepository.insertWithTenant(
                generatedId,
                tenantId,
                generatedId,
                req.getPhone(),
                PASSWORD_ENCODER.encode(req.getPassword()),
                req.getNickname());
    }

    // Implements [user-home-rbac/T2] 查询当前登录用户资料；只暴露非敏感字段，禁止返回密码
    @Override
    public UserProfileResp getProfile(String userId) {
        User user = userRepository.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "用户不存在");
        }
        UserProfileResp resp = new UserProfileResp();
        resp.setUserId(user.getId());
        resp.setGlobalUserId(resolveGlobalUserId(user));
        resp.setPhone(user.getPhone());
        resp.setNickname(user.getNickname());
        return resp;
    }

    // Implements [user-home-rbac/T2] 修改密码：校验原密码（BCrypt/历史 MD5），原密码错误返回明确失败码
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(String userId, ChangePasswordReq req) {
        User user = userRepository.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "用户不存在");
        }
        if (!matchesPassword(req.getOldPassword(), user.getPassword())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "原密码错误");
        }
        user.setPassword(PASSWORD_ENCODER.encode(req.getNewPassword()));
        userRepository.updateById(user);
    }

    // Implements [user-home-rbac/T2] 更新资料：手机号唯一性校验，与注册逻辑一致
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateProfile(String userId, UserUpdateReq req) {
        User user = userRepository.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "用户不存在");
        }
        if (req.getPhone() != null && !req.getPhone().isBlank() && !req.getPhone().equals(user.getPhone())) {
            LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(User::getPhone, req.getPhone());
            if (userRepository.selectCount(wrapper) > 0) {
                throw new BusinessException(ResultCode.VALIDATE_FAILED, "手机号已被注册");
            }
            user.setPhone(req.getPhone());
        }
        if (req.getNickname() != null && !req.getNickname().isBlank()) {
            user.setNickname(req.getNickname());
        }
        userRepository.updateById(user);
    }

    // Implements [user-home-rbac/T2] 注销：软删除（MyBatis-Plus logic-delete 置 is_deleted=1），保留审计，注销后无法再登录
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deactivate(String userId) {
        User user = userRepository.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "用户不存在");
        }
        userRepository.deleteById(userId);
    }

    // Implements [P0-D] DSAR 删除闭环：立即匿名化 PII + 标记删除 + 保留审计；仅允许操作本人数据
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void dsarDelete(String userId, String operatorUserId) {
        requireSelf(userId, operatorUserId);
        User user = userRepository.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "用户不存在");
        }
        // 归属二次校验：仅影响「当前请求租户」下的目标用户行（resourceId + tenantId 双条件）
        String tenantId = TenantContext.getOrDefault();
        String anonPhone = "anon_" + userId;
        String anonPassword = PASSWORD_ENCODER.encode(IdWorker.getIdStr());
        int affected = userRepository.anonymizeUser(userId, tenantId, anonPhone, anonPassword, ANON_NICKNAME, operatorUserId);
        if (affected == 0) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "用户不存在或无权操作");
        }
    }

    // Implements [P0-D] 数据可携带导出：PII 结构化视图（手机号脱敏、不导出密码）；仅允许导出本人数据
    @Override
    public UserDataExportResp exportUserData(String userId, String operatorUserId) {
        requireSelf(userId, operatorUserId);
        User user = userRepository.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "用户不存在");
        }
        UserDataExportResp resp = new UserDataExportResp();
        resp.setUserId(user.getId());
        resp.setGlobalUserId(resolveGlobalUserId(user));
        resp.setPhoneMasked(maskPhone(user.getPhone()));
        resp.setNickname(user.getNickname());
        resp.setRegion(dataResidencyRegion);
        resp.setCreateTime(user.getCreateTime());
        resp.setExportedAt(LocalDateTime.now());
        return resp;
    }

    /** Implements [P0-D] 归属二次校验：数据主体请求仅允许操作本人（越权抛 FORBIDDEN）。 */
    private void requireSelf(String userId, String operatorUserId) {
        if (operatorUserId == null || operatorUserId.isBlank() || !operatorUserId.equals(userId)) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权操作该用户数据");
        }
    }

    /** Implements [P0-D] 手机号脱敏：保留前 3 与后 4 位，中间以 **** 掩码（长度不足时全掩码）。 */
    private String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return phone;
        }
        int len = phone.length();
        if (len < 7) {
            return "*".repeat(len);
        }
        return phone.substring(0, 3) + "****" + phone.substring(len - 4);
    }

    private boolean matchesPassword(String rawPassword, String storedPassword) {
        if (rawPassword == null || storedPassword == null) {
            return false;
        }
        if (storedPassword.startsWith("$2")) {
            return PASSWORD_ENCODER.matches(rawPassword, storedPassword);
        }
        String md5Password = DigestUtils.md5DigestAsHex(rawPassword.getBytes(StandardCharsets.UTF_8));
        return md5Password.equals(storedPassword);
    }

    private String resolveGlobalUserId(User user) {
        if (user == null) {
            return null;
        }
        return user.getGlobalUserId() == null || user.getGlobalUserId().isBlank()
                ? user.getId()
                : user.getGlobalUserId();
    }

    // Implements [D4/W2.4] 解析用户所属租户；无记录时回落默认租户（与 TenantContext.DEFAULT_TENANT 对齐）
    private String resolveTenantId(User user) {
        String tenantId = userRepository.selectTenantIdByPhone(user.getPhone());
        return (tenantId == null || tenantId.isBlank()) ? TenantContext.DEFAULT_TENANT : tenantId;
    }
}

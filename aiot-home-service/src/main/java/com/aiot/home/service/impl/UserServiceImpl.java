package com.aiot.home.service.impl;

import com.aiot.common.api.ResultCode;
import com.aiot.common.security.jwt.AiotJwtService;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.tenant.TenantContext;
import com.aiot.home.dto.LoginReq;
import com.aiot.home.dto.LoginResp;
import com.aiot.home.dto.RegisterReq;
import com.aiot.home.entity.User;
import com.aiot.home.repository.UserRepository;
import com.aiot.home.service.UserService;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;

@Service
public class UserServiceImpl implements UserService {

    private static final BCryptPasswordEncoder PASSWORD_ENCODER = new BCryptPasswordEncoder();

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AiotJwtService jwtService;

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
        // 检查手机号是否已注册
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(User::getPhone, req.getPhone());
        if (userRepository.selectCount(wrapper) > 0) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "手机号已被注册");
        }

        User user = new User();
        String generatedId = IdWorker.getIdStr();
        user.setId(generatedId);
        user.setGlobalUserId(generatedId);
        user.setPhone(req.getPhone());
        user.setNickname(req.getNickname());
        user.setPassword(PASSWORD_ENCODER.encode(req.getPassword()));

        userRepository.insert(user);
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

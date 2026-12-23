package com.aiot.device.service.impl;

import com.aiot.common.api.ResultCode;
import com.aiot.common.dto.tenant.TenantProvisionReq;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.security.jwt.AiotJwtService;
import com.aiot.device.dto.TenantCreateReq;
import com.aiot.device.dto.TenantMemberAddReq;
import com.aiot.device.dto.TenantMemberResp;
import com.aiot.device.dto.TenantMemberRoleUpdateReq;
import com.aiot.device.dto.TenantResp;
import com.aiot.device.dto.TenantSwitchResp;
import com.aiot.device.dto.TenantUpdateReq;
import com.aiot.device.entity.Tenant;
import com.aiot.device.entity.TenantMember;
import com.aiot.device.metrics.GrowthFunnelMetrics;
import com.aiot.device.model.TenantRole;
import com.aiot.device.repository.TenantMemberRepository;
import com.aiot.device.repository.TenantRepository;
import com.aiot.device.service.TenantService;
import com.aiot.device.utils.UserContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 多租户管理面实现（Implements [T3/P2]）。
 */
@Slf4j
@Service
public class TenantServiceImpl implements TenantService {

    /** 平台级主数据新增时的默认启用状态。 */
    private static final int STATUS_ENABLED = 1;

    /** 平台级主数据停用状态。 */
    private static final int STATUS_DISABLED = 0;

    private final TenantRepository tenantRepository;
    private final TenantMemberRepository tenantMemberRepository;
    private final AiotJwtService jwtService;
    private final GrowthFunnelMetrics growthFunnelMetrics;

    public TenantServiceImpl(TenantRepository tenantRepository,
                             TenantMemberRepository tenantMemberRepository,
                             AiotJwtService jwtService,
                             GrowthFunnelMetrics growthFunnelMetrics) {
        this.tenantRepository = tenantRepository;
        this.tenantMemberRepository = tenantMemberRepository;
        this.jwtService = jwtService;
        this.growthFunnelMetrics = growthFunnelMetrics;
    }

    // ---- 租户 CRUD ----

    @Override
    @Transactional(rollbackFor = Exception.class, readOnly = false)
    public String createTenant(TenantCreateReq req) {
        Tenant tenant = new Tenant();
        tenant.setName(req.getName());
        tenant.setStatus(STATUS_ENABLED);
        tenantRepository.insert(tenant);
        // Implements [T3/GAP-04]：增长漏斗「获客」段埋点（租户创建成功 → tenant_signup_total +1）
        markSignupSafely();
        return tenant.getId();
    }

    @Override
    public List<TenantResp> listTenants() {
        return tenantRepository.selectList(null).stream().map(this::toTenantResp).toList();
    }

    @Override
    public TenantResp getTenant(String tenantId) {
        return toTenantResp(requireTenant(tenantId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class, readOnly = false)
    public void updateTenant(String tenantId, TenantUpdateReq req) {
        Tenant tenant = requireTenant(tenantId);
        if (StringUtils.hasText(req.getName())) {
            tenant.setName(req.getName());
        }
        if (req.getStatus() != null) {
            if (req.getStatus() != STATUS_ENABLED && req.getStatus() != STATUS_DISABLED) {
                throw new BusinessException(ResultCode.VALIDATE_FAILED, "status 取值 0 或 1");
            }
            tenant.setStatus(req.getStatus());
        }
        tenantRepository.updateById(tenant);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, readOnly = false)
    public void deleteTenant(String tenantId) {
        requireTenant(tenantId);
        tenantRepository.deleteById(tenantId);
    }

    // ---- 租户成员管理 ----

    @Override
    @Transactional(rollbackFor = Exception.class, readOnly = false)
    public void addMember(String tenantId, TenantMemberAddReq req) {
        requireTenant(tenantId);
        int role = req.getRole() == null ? TenantRole.MEMBER.getCode() : req.getRole();
        if (!TenantRole.isValidCode(role)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "role 取值 1/2/3");
        }
        if (tenantMemberRepository.selectRole(tenantId, req.getUserId()) != null) {
            throw new BusinessException(ResultCode.TENANT_MEMBER_EXISTS, "用户已是该租户成员");
        }
        TenantMember member = new TenantMember();
        member.setTenantId(tenantId);
        member.setUserId(req.getUserId());
        member.setRole(role);
        tenantMemberRepository.insert(member);
    }

    @Override
    public List<TenantMemberResp> listMembers(String tenantId) {
        LambdaQueryWrapper<TenantMember> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TenantMember::getTenantId, tenantId);
        return tenantMemberRepository.selectList(wrapper).stream().map(this::toMemberResp).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class, readOnly = false)
    public void removeMember(String tenantId, String userId) {
        if (tenantMemberRepository.selectRole(tenantId, userId) == null) {
            throw new BusinessException(ResultCode.RESOURCE_NOT_FOUND, "成员不存在");
        }
        LambdaQueryWrapper<TenantMember> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TenantMember::getTenantId, tenantId).eq(TenantMember::getUserId, userId);
        tenantMemberRepository.delete(wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, readOnly = false)
    public void updateMemberRole(String tenantId, String userId, TenantMemberRoleUpdateReq req) {
        if (!TenantRole.isValidCode(req.getRole())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "role 取值 1/2/3");
        }
        LambdaQueryWrapper<TenantMember> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TenantMember::getTenantId, tenantId).eq(TenantMember::getUserId, userId);
        TenantMember member = tenantMemberRepository.selectOne(wrapper);
        if (member == null) {
            throw new BusinessException(ResultCode.RESOURCE_NOT_FOUND, "成员不存在");
        }
        member.setRole(req.getRole());
        tenantMemberRepository.updateById(member);
    }

    // ---- 租户切换 ----

    @Override
    public TenantSwitchResp switchTenant(String tenantId) {
        UserContext.UserInfo user = UserContext.get();
        if (user == null || !StringUtils.hasText(user.getUserId())) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "缺少用户身份上下文");
        }
        Integer role = tenantMemberRepository.selectRole(tenantId, user.getUserId());
        if (role == null) {
            throw new BusinessException(ResultCode.FORBIDDEN, "不是该租户成员，无法切换");
        }
        Tenant tenant = requireTenant(tenantId);
        if (tenant.getStatus() != null && tenant.getStatus() == STATUS_DISABLED) {
            throw new BusinessException(ResultCode.FORBIDDEN, "租户已停用");
        }
        String token = jwtService.issueUserToken(
                user.getUserId(), user.getGlobalUserId(), user.getPhone(), tenantId);
        TenantSwitchResp resp = new TenantSwitchResp();
        resp.setTenantId(tenantId);
        resp.setToken(token);
        return resp;
    }

    // ---- 注册开通（内部） ----

    @Override
    @Transactional(rollbackFor = Exception.class, readOnly = false)
    public String provisionTenant(TenantProvisionReq req) {
        String tenantId = req.getTenantId();
        int memberRole;
        if (StringUtils.hasText(tenantId)) {
            requireTenant(tenantId);
            memberRole = TenantRole.MEMBER.getCode();
        } else {
            Tenant tenant = new Tenant();
            tenant.setName(StringUtils.hasText(req.getNickname()) ? req.getNickname() : req.getUserId());
            tenant.setStatus(STATUS_ENABLED);
            tenantRepository.insert(tenant);
            tenantId = tenant.getId();
            memberRole = TenantRole.OWNER.getCode();
        }
        if (StringUtils.hasText(req.getUserId())
                && tenantMemberRepository.selectRole(tenantId, req.getUserId()) == null) {
            TenantMember member = new TenantMember();
            member.setTenantId(tenantId);
            member.setUserId(req.getUserId());
            member.setRole(memberRole);
            tenantMemberRepository.insert(member);
        }
        return tenantId;
    }

    // ---- 租户自助开通 ----

    @Override
    @Transactional(rollbackFor = Exception.class, readOnly = false)
    public String selfServiceCreateTenant(TenantCreateReq req) {
        UserContext.UserInfo user = UserContext.get();
        if (user == null || !StringUtils.hasText(user.getUserId())) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "缺少用户身份上下文");
        }
        String userId = user.getUserId();

        // Implements [T2] 幂等：调用方已拥有租户（role=OWNER）则直接返回，不重复创建
        String ownedTenantId = findOwnedTenantId(userId);
        if (ownedTenantId != null) {
            return ownedTenantId;
        }

        Tenant tenant = new Tenant();
        tenant.setName(req.getName());
        tenant.setStatus(STATUS_ENABLED);
        tenantRepository.insert(tenant);

        // 复用既有成员写入逻辑，调用方自动成为所有者（role=1）
        TenantMemberAddReq memberReq = new TenantMemberAddReq();
        memberReq.setUserId(userId);
        memberReq.setRole(TenantRole.OWNER.getCode());
        addMember(tenant.getId(), memberReq);

        // Implements [T3/GAP-04]：增长漏斗「获客」段埋点；仅在实际新建租户时 +1
        // （幂等复用既有租户的早期返回不计数，避免重复计获客）
        markSignupSafely();

        return tenant.getId();
    }

    /**
     * Implements [T3/GAP-04]：上报「新租户获客」。
     *
     * <p>best-effort：依赖缺失（如单测未注入）或异常一律降级为日志，绝不阻断租户创建主链路。</p>
     */
    private void markSignupSafely() {
        if (growthFunnelMetrics == null) {
            return;
        }
        try {
            growthFunnelMetrics.markSignup();
        } catch (Exception ex) {
            log.warn("Growth funnel signup instrumentation failed", ex);
        }
    }

    /** 查询调用方作为所有者（role=OWNER）的任一租户 ID；无则返回 {@code null}。 */
    private String findOwnedTenantId(String userId) {
        LambdaQueryWrapper<TenantMember> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TenantMember::getUserId, userId)
                .eq(TenantMember::getRole, TenantRole.OWNER.getCode());
        List<TenantMember> owned = tenantMemberRepository.selectList(wrapper);
        return owned.isEmpty() ? null : owned.get(0).getTenantId();
    }

    private Tenant requireTenant(String tenantId) {
        Tenant tenant = tenantRepository.selectById(tenantId);
        if (tenant == null) {
            throw new BusinessException(ResultCode.TENANT_NOT_FOUND, "租户不存在");
        }
        return tenant;
    }

    private TenantResp toTenantResp(Tenant tenant) {
        TenantResp resp = new TenantResp();
        resp.setId(tenant.getId());
        resp.setName(tenant.getName());
        resp.setStatus(tenant.getStatus());
        resp.setCreateTime(tenant.getCreateTime());
        return resp;
    }

    private TenantMemberResp toMemberResp(TenantMember member) {
        TenantMemberResp resp = new TenantMemberResp();
        resp.setId(member.getId());
        resp.setTenantId(member.getTenantId());
        resp.setUserId(member.getUserId());
        resp.setRole(member.getRole());
        TenantRole role = TenantRole.fromCode(member.getRole());
        resp.setRoleName(role == null ? null : role.getDesc());
        return resp;
    }
}

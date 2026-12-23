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
import com.aiot.device.model.TenantRole;
import com.aiot.device.repository.TenantMemberRepository;
import com.aiot.device.repository.TenantRepository;
import com.aiot.device.utils.UserContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 多租户管理面服务单测（Implements [T3/P2]）。
 *
 * <p>覆盖：①tenant CRUD 成功/失败；③跨租户/非成员拒绝；④租户角色校验；
 * ⑤租户切换（成员可切、非成员拒绝）；⑥注册开通写入正确 tenant_id。</p>
 */
@ExtendWith(MockitoExtension.class)
class TenantServiceImplTest {

    @Mock
    private TenantRepository tenantRepository;

    @Mock
    private TenantMemberRepository tenantMemberRepository;

    @Mock
    private AiotJwtService jwtService;

    @InjectMocks
    private TenantServiceImpl tenantService;

    @AfterEach
    void cleanUserContext() {
        UserContext.remove();
    }

    // ---- ①tenant CRUD ----

    @Test
    void createTenant_shouldInsertAndReturnId() {
        when(tenantRepository.insert(any(Tenant.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, Tenant.class).setId("t-1");
            return 1;
        });

        TenantCreateReq req = new TenantCreateReq();
        req.setName("ACME 科技");

        String id = tenantService.createTenant(req);

        assertEquals("t-1", id);
        ArgumentCaptor<Tenant> captor = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantRepository).insert(captor.capture());
        assertEquals("ACME 科技", captor.getValue().getName());
        assertEquals(1, captor.getValue().getStatus());
    }

    @Test
    void listTenants_shouldMapToResp() {
        Tenant tenant = new Tenant();
        tenant.setId("t-1");
        tenant.setName("ACME");
        tenant.setStatus(1);
        when(tenantRepository.selectList(null)).thenReturn(List.of(tenant));

        List<TenantResp> result = tenantService.listTenants();

        assertEquals(1, result.size());
        assertEquals("t-1", result.get(0).getId());
        assertEquals("ACME", result.get(0).getName());
    }

    @Test
    void getTenant_shouldThrow404WhenMissing() {
        when(tenantRepository.selectById("t-missing")).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> tenantService.getTenant("t-missing"));
        assertEquals(ResultCode.TENANT_NOT_FOUND, ex.getResultCode());
    }

    @Test
    void updateTenant_shouldOnlyUpdateProvidedFields() {
        Tenant tenant = new Tenant();
        tenant.setId("t-1");
        tenant.setName("old");
        tenant.setStatus(1);
        when(tenantRepository.selectById("t-1")).thenReturn(tenant);

        TenantUpdateReq req = new TenantUpdateReq();
        req.setStatus(0);

        tenantService.updateTenant("t-1", req);

        ArgumentCaptor<Tenant> captor = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantRepository).updateById(captor.capture());
        assertEquals("old", captor.getValue().getName());
        assertEquals(0, captor.getValue().getStatus());
    }

    @Test
    void updateTenant_shouldRejectInvalidStatus() {
        Tenant tenant = new Tenant();
        tenant.setId("t-1");
        when(tenantRepository.selectById("t-1")).thenReturn(tenant);

        TenantUpdateReq req = new TenantUpdateReq();
        req.setStatus(5);

        BusinessException ex = assertThrows(BusinessException.class, () -> tenantService.updateTenant("t-1", req));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
        verify(tenantRepository, never()).updateById(any(Tenant.class));
    }

    @Test
    void deleteTenant_shouldLogicalDeleteWhenExists() {
        Tenant tenant = new Tenant();
        tenant.setId("t-1");
        when(tenantRepository.selectById("t-1")).thenReturn(tenant);

        tenantService.deleteTenant("t-1");

        verify(tenantRepository).deleteById("t-1");
    }

    @Test
    void deleteTenant_shouldThrow404WhenMissing() {
        when(tenantRepository.selectById("t-missing")).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> tenantService.deleteTenant("t-missing"));
        assertEquals(ResultCode.TENANT_NOT_FOUND, ex.getResultCode());
        verify(tenantRepository, never()).deleteById(any(String.class));
    }

    // ---- ②租户成员管理 ----

    @Test
    void addMember_shouldDefaultRoleToMemberAndInsert() {
        when(tenantRepository.selectById("t-1")).thenReturn(enabledTenant("t-1"));
        when(tenantMemberRepository.selectRole("t-1", "u-9")).thenReturn(null);

        TenantMemberAddReq req = new TenantMemberAddReq();
        req.setUserId("u-9");

        tenantService.addMember("t-1", req);

        ArgumentCaptor<TenantMember> captor = ArgumentCaptor.forClass(TenantMember.class);
        verify(tenantMemberRepository).insert(captor.capture());
        assertEquals("t-1", captor.getValue().getTenantId());
        assertEquals("u-9", captor.getValue().getUserId());
        assertEquals(TenantRole.MEMBER.getCode(), captor.getValue().getRole());
    }

    @Test
    void addMember_shouldRejectDuplicate() {
        when(tenantRepository.selectById("t-1")).thenReturn(enabledTenant("t-1"));
        when(tenantMemberRepository.selectRole("t-1", "u-9")).thenReturn(TenantRole.MEMBER.getCode());

        TenantMemberAddReq req = new TenantMemberAddReq();
        req.setUserId("u-9");

        BusinessException ex = assertThrows(BusinessException.class, () -> tenantService.addMember("t-1", req));
        assertEquals(ResultCode.TENANT_MEMBER_EXISTS, ex.getResultCode());
        verify(tenantMemberRepository, never()).insert(any(TenantMember.class));
    }

    @Test
    void addMember_shouldRejectInvalidRole() {
        when(tenantRepository.selectById("t-1")).thenReturn(enabledTenant("t-1"));

        TenantMemberAddReq req = new TenantMemberAddReq();
        req.setUserId("u-9");
        req.setRole(9);

        BusinessException ex = assertThrows(BusinessException.class, () -> tenantService.addMember("t-1", req));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
        verify(tenantMemberRepository, never()).insert(any(TenantMember.class));
    }

    @Test
    void listMembers_shouldFillRoleName() {
        TenantMember member = new TenantMember();
        member.setId("m-1");
        member.setTenantId("t-1");
        member.setUserId("u-1");
        member.setRole(TenantRole.ADMIN.getCode());
        when(tenantMemberRepository.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(member));

        List<TenantMemberResp> result = tenantService.listMembers("t-1");

        assertEquals(1, result.size());
        assertEquals("u-1", result.get(0).getUserId());
        assertEquals(TenantRole.ADMIN.getCode(), result.get(0).getRole());
        assertEquals(TenantRole.ADMIN.getDesc(), result.get(0).getRoleName());
    }

    @Test
    void removeMember_shouldThrow404WhenNotMember() {
        when(tenantMemberRepository.selectRole("t-1", "u-9")).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> tenantService.removeMember("t-1", "u-9"));
        assertEquals(ResultCode.RESOURCE_NOT_FOUND, ex.getResultCode());
    }

    @Test
    void removeMember_shouldDeleteWhenMember() {
        when(tenantMemberRepository.selectRole("t-1", "u-9")).thenReturn(TenantRole.MEMBER.getCode());

        tenantService.removeMember("t-1", "u-9");

        verify(tenantMemberRepository).delete(any(LambdaQueryWrapper.class));
    }

    @Test
    void updateMemberRole_shouldUpdateWhenMember() {
        TenantMember member = new TenantMember();
        member.setId("m-1");
        member.setTenantId("t-1");
        member.setUserId("u-9");
        member.setRole(TenantRole.MEMBER.getCode());
        when(tenantMemberRepository.selectOne(any(LambdaQueryWrapper.class))).thenReturn(member);

        TenantMemberRoleUpdateReq req = new TenantMemberRoleUpdateReq();
        req.setRole(TenantRole.ADMIN.getCode());

        tenantService.updateMemberRole("t-1", "u-9", req);

        ArgumentCaptor<TenantMember> captor = ArgumentCaptor.forClass(TenantMember.class);
        verify(tenantMemberRepository).updateById(captor.capture());
        assertEquals(TenantRole.ADMIN.getCode(), captor.getValue().getRole());
    }

    @Test
    void updateMemberRole_shouldThrow404WhenNotMember() {
        when(tenantMemberRepository.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);

        TenantMemberRoleUpdateReq req = new TenantMemberRoleUpdateReq();
        req.setRole(TenantRole.ADMIN.getCode());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> tenantService.updateMemberRole("t-1", "u-9", req));
        assertEquals(ResultCode.RESOURCE_NOT_FOUND, ex.getResultCode());
        verify(tenantMemberRepository, never()).updateById(any(TenantMember.class));
    }

    @Test
    void updateMemberRole_shouldRejectInvalidRole() {
        TenantMemberRoleUpdateReq req = new TenantMemberRoleUpdateReq();
        req.setRole(9);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> tenantService.updateMemberRole("t-1", "u-9", req));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
        verify(tenantMemberRepository, never()).updateById(any(TenantMember.class));
    }

    // ---- ⑤租户切换 ----

    @Test
    void switchTenant_shouldIssueTokenWhenMember() {
        UserContext.set(new UserContext.UserInfo("u-1", "gu-1", "13800138000"));
        when(tenantMemberRepository.selectRole("t-2", "u-1")).thenReturn(TenantRole.MEMBER.getCode());
        when(tenantRepository.selectById("t-2")).thenReturn(enabledTenant("t-2"));
        when(jwtService.issueUserToken("u-1", "gu-1", "13800138000", "t-2")).thenReturn("switched-token");

        TenantSwitchResp resp = tenantService.switchTenant("t-2");

        assertEquals("t-2", resp.getTenantId());
        assertEquals("switched-token", resp.getToken());
        verify(jwtService).issueUserToken("u-1", "gu-1", "13800138000", "t-2");
    }

    @Test
    void switchTenant_shouldRejectNonMember() {
        UserContext.set(new UserContext.UserInfo("u-1", "gu-1", "13800138000"));
        when(tenantMemberRepository.selectRole("t-2", "u-1")).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> tenantService.switchTenant("t-2"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
        verify(jwtService, never()).issueUserToken(any(), any(), any(), any());
    }

    @Test
    void switchTenant_shouldRejectWhenNoUserContext() {
        BusinessException ex = assertThrows(BusinessException.class, () -> tenantService.switchTenant("t-2"));
        assertEquals(ResultCode.UNAUTHORIZED, ex.getResultCode());
    }

    @Test
    void switchTenant_shouldRejectDisabledTenant() {
        UserContext.set(new UserContext.UserInfo("u-1", "gu-1", "13800138000"));
        when(tenantMemberRepository.selectRole("t-2", "u-1")).thenReturn(TenantRole.MEMBER.getCode());
        Tenant disabled = enabledTenant("t-2");
        disabled.setStatus(0);
        when(tenantRepository.selectById("t-2")).thenReturn(disabled);

        BusinessException ex = assertThrows(BusinessException.class, () -> tenantService.switchTenant("t-2"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
        verify(jwtService, never()).issueUserToken(any(), any(), any(), any());
    }

    // ---- ⑥注册开通 ----

    @Test
    void provisionTenant_shouldCreatePersonalTenantWhenNoTenantId() {
        when(tenantRepository.insert(any(Tenant.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, Tenant.class).setId("t-personal");
            return 1;
        });
        when(tenantMemberRepository.selectRole("t-personal", "u-1")).thenReturn(null);

        TenantProvisionReq req = new TenantProvisionReq();
        req.setUserId("u-1");
        req.setNickname("张三");

        String tenantId = tenantService.provisionTenant(req);

        assertEquals("t-personal", tenantId);
        ArgumentCaptor<TenantMember> captor = ArgumentCaptor.forClass(TenantMember.class);
        verify(tenantMemberRepository).insert(captor.capture());
        assertEquals(TenantRole.OWNER.getCode(), captor.getValue().getRole());
        assertEquals("t-personal", captor.getValue().getTenantId());
    }

    @Test
    void provisionTenant_shouldJoinExistingTenantWhenTenantIdPresent() {
        when(tenantRepository.selectById("t-join")).thenReturn(enabledTenant("t-join"));
        when(tenantMemberRepository.selectRole("t-join", "u-1")).thenReturn(null);

        TenantProvisionReq req = new TenantProvisionReq();
        req.setUserId("u-1");
        req.setNickname("李四");
        req.setTenantId("t-join");

        String tenantId = tenantService.provisionTenant(req);

        assertEquals("t-join", tenantId);
        ArgumentCaptor<TenantMember> captor = ArgumentCaptor.forClass(TenantMember.class);
        verify(tenantMemberRepository).insert(captor.capture());
        assertEquals(TenantRole.MEMBER.getCode(), captor.getValue().getRole());
        verify(tenantRepository, never()).insert(any(Tenant.class));
    }

    @Test
    void provisionTenant_shouldSkipMemberInsertWhenAlreadyMember() {
        when(tenantRepository.selectById("t-join")).thenReturn(enabledTenant("t-join"));
        when(tenantMemberRepository.selectRole("t-join", "u-1")).thenReturn(TenantRole.MEMBER.getCode());

        TenantProvisionReq req = new TenantProvisionReq();
        req.setUserId("u-1");
        req.setTenantId("t-join");

        String tenantId = tenantService.provisionTenant(req);

        assertEquals("t-join", tenantId);
        verify(tenantMemberRepository, never()).insert(any(TenantMember.class));
    }

    @Test
    void provisionTenant_shouldThrow404WhenTargetTenantMissing() {
        when(tenantRepository.selectById("t-missing")).thenReturn(null);

        TenantProvisionReq req = new TenantProvisionReq();
        req.setUserId("u-1");
        req.setTenantId("t-missing");

        BusinessException ex = assertThrows(BusinessException.class, () -> tenantService.provisionTenant(req));
        assertEquals(ResultCode.TENANT_NOT_FOUND, ex.getResultCode());
    }

    // ---- ⑦自助开通（Implements [T2]） ----

    @Test
    void selfServiceCreateTenant_shouldCreateTenantAndBecomeOwner() {
        UserContext.set(new UserContext.UserInfo("u-self", "gu-self", "13800138000"));
        when(tenantMemberRepository.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());
        when(tenantRepository.insert(any(Tenant.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, Tenant.class).setId("t-self");
            return 1;
        });
        when(tenantRepository.selectById("t-self")).thenReturn(enabledTenant("t-self"));
        when(tenantMemberRepository.selectRole("t-self", "u-self")).thenReturn(null);

        TenantCreateReq req = new TenantCreateReq();
        req.setName("自助租户");

        String tenantId = tenantService.selfServiceCreateTenant(req);

        assertEquals("t-self", tenantId);
        ArgumentCaptor<Tenant> tenantCaptor = ArgumentCaptor.forClass(Tenant.class);
        verify(tenantRepository).insert(tenantCaptor.capture());
        assertEquals("自助租户", tenantCaptor.getValue().getName());
        assertEquals(1, tenantCaptor.getValue().getStatus());
        ArgumentCaptor<TenantMember> memberCaptor = ArgumentCaptor.forClass(TenantMember.class);
        verify(tenantMemberRepository).insert(memberCaptor.capture());
        assertEquals("t-self", memberCaptor.getValue().getTenantId());
        assertEquals("u-self", memberCaptor.getValue().getUserId());
        assertEquals(TenantRole.OWNER.getCode(), memberCaptor.getValue().getRole());
    }

    @Test
    void selfServiceCreateTenant_shouldBeIdempotentWhenAlreadyOwner() {
        UserContext.set(new UserContext.UserInfo("u-self", "gu-self", "13800138000"));
        TenantMember owned = new TenantMember();
        owned.setTenantId("t-owned");
        owned.setUserId("u-self");
        owned.setRole(TenantRole.OWNER.getCode());
        when(tenantMemberRepository.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(owned));

        TenantCreateReq req = new TenantCreateReq();
        req.setName("重复开通");

        String tenantId = tenantService.selfServiceCreateTenant(req);

        assertEquals("t-owned", tenantId, "重复自助开通应幂等返回既有租户");
        verify(tenantRepository, never()).insert(any(Tenant.class));
        verify(tenantMemberRepository, never()).insert(any(TenantMember.class));
    }

    @Test
    void selfServiceCreateTenant_shouldRejectWhenNoUserContext() {
        TenantCreateReq req = new TenantCreateReq();
        req.setName("未登录");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> tenantService.selfServiceCreateTenant(req));
        assertEquals(ResultCode.UNAUTHORIZED, ex.getResultCode());
        verify(tenantRepository, never()).insert(any(Tenant.class));
    }

    private Tenant enabledTenant(String id) {
        Tenant tenant = new Tenant();
        tenant.setId(id);
        tenant.setStatus(1);
        return tenant;
    }
}

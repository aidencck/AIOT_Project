package com.aiot.device.aspect;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.device.annotation.RequireTenantRole;
import com.aiot.device.repository.TenantMemberRepository;
import com.aiot.device.utils.UserContext;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.Signature;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.context.request.RequestContextHolder;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户角色鉴权切面单测（Implements [T3/P2]）。
 *
 * <p>覆盖：fail-closed（缺身份 → 401；缺 tenantId → 400；非成员 → 403；角色不足 → 403）
 * 以及角色满足时放行。</p>
 */
class RequireTenantRoleAspectTest {

    private TenantMemberRepository tenantMemberRepository;
    private RequireTenantRoleAspect aspect;

    @AfterEach
    void clean() {
        UserContext.remove();
        RequestContextHolder.resetRequestAttributes();
    }

    private void createAspect() {
        tenantMemberRepository = mock(TenantMemberRepository.class);
        aspect = new RequireTenantRoleAspect(tenantMemberRepository);
    }

    @Test
    void shouldAuthorizeWhenRoleSatisfiesMin() throws Exception {
        createAspect();
        UserContext.set(new UserContext.UserInfo("u-1", "gu-1", "13800138000"));
        when(tenantMemberRepository.selectRole("t-1", "u-1")).thenReturn(2);

        JoinPoint joinPoint = mockJoinPoint("addMember", new Object[]{"t-1", new Object()}, new String[]{"tenantId", "req"});
        RequireTenantRole annotation = annotation("addMember", String.class, Object.class);

        aspect.before(joinPoint, annotation);

        verify(tenantMemberRepository).selectRole("t-1", "u-1");
    }

    @Test
    void shouldRejectWhenNotAuthenticated() throws Exception {
        createAspect();

        JoinPoint joinPoint = mockJoinPoint("addMember", new Object[]{"t-1", new Object()}, new String[]{"tenantId", "req"});
        RequireTenantRole annotation = annotation("addMember", String.class, Object.class);

        BusinessException ex = assertThrows(BusinessException.class, () -> aspect.before(joinPoint, annotation));
        assertEquals(ResultCode.UNAUTHORIZED, ex.getResultCode());
    }

    @Test
    void shouldRejectWhenTenantIdMissing() throws Exception {
        createAspect();
        UserContext.set(new UserContext.UserInfo("u-1", "gu-1", "13800138000"));

        JoinPoint joinPoint = mockJoinPoint("noTenantParam", new Object[]{"t-1"}, new String[]{"id"});
        RequireTenantRole annotation = annotation("noTenantParam", String.class);

        BusinessException ex = assertThrows(BusinessException.class, () -> aspect.before(joinPoint, annotation));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
    }

    @Test
    void shouldRejectWhenNotMember() throws Exception {
        createAspect();
        UserContext.set(new UserContext.UserInfo("u-1", "gu-1", "13800138000"));
        when(tenantMemberRepository.selectRole("t-1", "u-1")).thenReturn(null);

        JoinPoint joinPoint = mockJoinPoint("addMember", new Object[]{"t-1", new Object()}, new String[]{"tenantId", "req"});
        RequireTenantRole annotation = annotation("addMember", String.class, Object.class);

        BusinessException ex = assertThrows(BusinessException.class, () -> aspect.before(joinPoint, annotation));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
        assertEquals("不是该租户成员", ex.getMessage());
    }

    @Test
    void shouldRejectWhenRoleInsufficient() throws Exception {
        createAspect();
        UserContext.set(new UserContext.UserInfo("u-1", "gu-1", "13800138000"));
        when(tenantMemberRepository.selectRole("t-1", "u-1")).thenReturn(3);

        JoinPoint joinPoint = mockJoinPoint("addMember", new Object[]{"t-1", new Object()}, new String[]{"tenantId", "req"});
        RequireTenantRole annotation = annotation("addMember", String.class, Object.class);

        BusinessException ex = assertThrows(BusinessException.class, () -> aspect.before(joinPoint, annotation));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
        assertEquals("无权限管理该租户成员", ex.getMessage());
    }

    @Test
    void shouldAuthorizeOwnerForRoleUpdate() throws Exception {
        createAspect();
        UserContext.set(new UserContext.UserInfo("u-1", "gu-1", "13800138000"));
        when(tenantMemberRepository.selectRole("t-1", "u-1")).thenReturn(1);

        JoinPoint joinPoint = mockJoinPoint("updateMemberRole",
                new Object[]{"t-1", "u-2", new Object()}, new String[]{"tenantId", "userId", "req"});
        RequireTenantRole annotation = annotation("updateMemberRole", String.class, String.class, Object.class);

        aspect.before(joinPoint, annotation);

        verify(tenantMemberRepository).selectRole("t-1", "u-1");
    }

    private RequireTenantRole annotation(String methodName, Class<?>... paramTypes) throws Exception {
        Method method = FakeController.class.getDeclaredMethod(methodName, paramTypes);
        return method.getAnnotation(RequireTenantRole.class);
    }

    private JoinPoint mockJoinPoint(String methodName, Object[] args, String[] parameterNames) throws Exception {
        JoinPoint joinPoint = mock(JoinPoint.class);
        MethodSignature signature = mock(MethodSignature.class);
        when(joinPoint.getArgs()).thenReturn(args);
        when(joinPoint.getSignature()).thenReturn((Signature) signature);
        when(signature.getParameterNames()).thenReturn(parameterNames);
        return joinPoint;
    }

    static class FakeController {
        @RequireTenantRole(minRole = 2, denyMessage = "无权限管理该租户成员")
        public void addMember(String tenantId, Object req) {
        }

        @RequireTenantRole(minRole = 1, denyMessage = "仅租户所有者可调整角色")
        public void updateMemberRole(String tenantId, String userId, Object req) {
        }

        @RequireTenantRole(minRole = 3)
        public void noTenantParam(String id) {
        }
    }
}

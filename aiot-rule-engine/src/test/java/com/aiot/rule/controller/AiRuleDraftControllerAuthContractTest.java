package com.aiot.rule.controller;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.security.PlatformRoleService;
import com.aiot.common.security.RequestUserContext;
import com.aiot.common.security.RequirePlatformRole;
import com.aiot.common.security.RequirePlatformRoleAspect;
import com.aiot.rule.dto.RuleDraftRequest;
import org.aspectj.lang.JoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * AiRuleDraftController 平台角色授权契约与越权回归测试（越权端点 P0 修复）。
 *
 * <p>机械覆盖：草稿生成写端点必须携带 {@link RequirePlatformRole}；
 * 并由 {@link RequirePlatformRoleAspect} fail-closed 拒绝无平台角色的登录用户（越权）。</p>
 */
class AiRuleDraftControllerAuthContractTest {

    @AfterEach
    void clean() {
        RequestUserContext.remove();
    }

    @Test
    void draftEndpointShouldRequirePlatformRole() throws Exception {
        assertNotNull(AiRuleDraftController.class.getMethod("draftRule", RuleDraftRequest.class)
                .getAnnotation(RequirePlatformRole.class), "生成规则草稿必须要求平台角色");
    }

    @Test
    void shouldRejectUnauthenticatedUser() throws Exception {
        RequirePlatformRoleAspect aspect = newAspect(Boolean.FALSE);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aspect.before(mock(JoinPoint.class), annotation()));
        assertEquals(ResultCode.UNAUTHORIZED, ex.getResultCode());
    }

    @Test
    void shouldRejectNonPlatformRoleUser() throws Exception {
        RequirePlatformRoleAspect aspect = newAspect(Boolean.FALSE);

        RequestUserContext.set(new RequestUserContext.UserInfo("u-1", "13800000000"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aspect.before(mock(JoinPoint.class), annotation()));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void shouldAllowPlatformRoleUser() throws Exception {
        RequirePlatformRoleAspect aspect = newAspect(Boolean.TRUE);

        RequestUserContext.set(new RequestUserContext.UserInfo("u-admin", "13800000001"));

        assertDoesNotThrow(() -> aspect.before(mock(JoinPoint.class), annotation()));
    }

    private RequirePlatformRoleAspect newAspect(boolean platformAdmin) {
        PlatformRoleService platformRoleService = mock(PlatformRoleService.class);
        when(platformRoleService.isPlatformAdmin(anyString())).thenReturn(platformAdmin);
        return new RequirePlatformRoleAspect(platformRoleService);
    }

    private RequirePlatformRole annotation() throws Exception {
        return AiRuleDraftController.class.getMethod("draftRule", RuleDraftRequest.class)
                .getAnnotation(RequirePlatformRole.class);
    }
}

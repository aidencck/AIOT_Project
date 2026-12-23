package com.aiot.rule.controller;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.security.PlatformRoleService;
import com.aiot.common.security.RequestUserContext;
import com.aiot.common.security.RequirePlatformRole;
import com.aiot.common.security.RequirePlatformRoleAspect;
import com.aiot.rule.dto.RuleApproveRequest;
import com.aiot.rule.dto.RuleDraftRequest;
import com.aiot.rule.dto.RuleUpdateRequest;
import org.aspectj.lang.JoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * AiRuleController 平台角色授权契约与越权回归测试（越权端点 P0 修复）。
 *
 * <p>机械覆盖：全部写/变更端点（draft/approve/reject/update/delete）必须携带 {@link RequirePlatformRole}；
 * 查询端点保持只读惯例（同域 {@link OpsAdminController} 读端点未受平台角色保护）。
 * 并由 {@link RequirePlatformRoleAspect} fail-closed 拒绝无平台角色的登录用户（越权）。</p>
 */
class AiRuleControllerAuthContractTest {

    @AfterEach
    void clean() {
        RequestUserContext.remove();
    }

    @Test
    void writeEndpointsShouldRequirePlatformRole() throws Exception {
        assertNotNull(AiRuleController.class.getMethod("draftRule", RuleDraftRequest.class)
                .getAnnotation(RequirePlatformRole.class), "生成规则草稿必须要求平台角色");
        assertNotNull(AiRuleController.class.getMethod("approveRule", String.class, RuleApproveRequest.class)
                .getAnnotation(RequirePlatformRole.class), "审批规则草稿必须要求平台角色");
        assertNotNull(AiRuleController.class.getMethod("rejectRule", String.class, Map.class)
                .getAnnotation(RequirePlatformRole.class), "驳回规则草稿必须要求平台角色");
        assertNotNull(AiRuleController.class.getMethod("updateRule", String.class, RuleUpdateRequest.class)
                .getAnnotation(RequirePlatformRole.class), "更新规则草稿必须要求平台角色");
        assertNotNull(AiRuleController.class.getMethod("deleteRule", String.class)
                .getAnnotation(RequirePlatformRole.class), "删除规则草稿必须要求平台角色");
    }

    @Test
    void listRulesShouldStayReadOnly() throws Exception {
        Method list = AiRuleController.class.getMethod("listRules", String.class);
        assertNull(list.getAnnotation(RequirePlatformRole.class), "只读查询端点保持现有惯例，不受平台角色保护");
    }

    @Test
    void shouldRejectUnauthenticatedUser() throws Exception {
        RequirePlatformRoleAspect aspect = newAspect(Boolean.FALSE);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aspect.before(mock(JoinPoint.class), annotation("draftRule")));
        assertEquals(ResultCode.UNAUTHORIZED, ex.getResultCode());
    }

    @Test
    void shouldRejectNonPlatformRoleUser() throws Exception {
        RequirePlatformRoleAspect aspect = newAspect(Boolean.FALSE);

        RequestUserContext.set(new RequestUserContext.UserInfo("u-1", "13800000000"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aspect.before(mock(JoinPoint.class), annotation("approveRule")));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void shouldAllowPlatformRoleUser() throws Exception {
        RequirePlatformRoleAspect aspect = newAspect(Boolean.TRUE);

        RequestUserContext.set(new RequestUserContext.UserInfo("u-admin", "13800000001"));

        assertDoesNotThrow(() -> aspect.before(mock(JoinPoint.class), annotation("deleteRule")));
    }

    private RequirePlatformRoleAspect newAspect(boolean platformAdmin) {
        PlatformRoleService platformRoleService = mock(PlatformRoleService.class);
        when(platformRoleService.isPlatformAdmin(anyString())).thenReturn(platformAdmin);
        return new RequirePlatformRoleAspect(platformRoleService);
    }

    private RequirePlatformRole annotation(String methodName) throws Exception {
        Method method = switch (methodName) {
            case "draftRule" -> AiRuleController.class.getMethod("draftRule", RuleDraftRequest.class);
            case "approveRule" -> AiRuleController.class.getMethod("approveRule", String.class, RuleApproveRequest.class);
            case "rejectRule" -> AiRuleController.class.getMethod("rejectRule", String.class, Map.class);
            case "updateRule" -> AiRuleController.class.getMethod("updateRule", String.class, RuleUpdateRequest.class);
            case "deleteRule" -> AiRuleController.class.getMethod("deleteRule", String.class);
            default -> throw new IllegalArgumentException("unknown method: " + methodName);
        };
        return method.getAnnotation(RequirePlatformRole.class);
    }
}

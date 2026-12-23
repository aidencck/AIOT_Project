package com.aiot.device.controller;

import com.aiot.common.security.RequirePlatformRole;
import com.aiot.device.annotation.RequireTenantRole;
import com.aiot.device.dto.TenantCreateReq;
import com.aiot.device.dto.TenantMemberAddReq;
import com.aiot.device.dto.TenantMemberRoleUpdateReq;
import com.aiot.device.dto.TenantUpdateReq;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 多租户管理面端点鉴权矩阵契约测试（Implements [T3/P2]）。
 *
 * <p>机械校验：tenant CRUD 端点必须携带 {@link RequirePlatformRole}（越权非平台角色 → 403）；
 * 成员管理与切换端点必须携带 {@link RequireTenantRole} 且最小角色符合设计。</p>
 */
class TenantControllerAuthContractTest {

    @Test
    void controllerShouldBeUnderV1TenantsMapping() {
        RequestMapping mapping = TenantController.class.getAnnotation(RequestMapping.class);
        assertNotNull(mapping);
        assertEquals("/api/v1/tenants", mapping.value()[0]);
        assertNotNull(TenantController.class.getAnnotation(RestController.class));
    }

    @Test
    void tenantCrudShouldRequirePlatformRole() throws Exception {
        Method create = TenantController.class.getMethod("createTenant", TenantCreateReq.class);
        Method list = TenantController.class.getMethod("listTenants");
        Method get = TenantController.class.getMethod("getTenant", String.class);
        Method update = TenantController.class.getMethod("updateTenant", String.class, TenantUpdateReq.class);
        Method delete = TenantController.class.getMethod("deleteTenant", String.class);

        assertNotNull(create.getAnnotation(RequirePlatformRole.class), "创建租户必须要求平台角色");
        assertNotNull(list.getAnnotation(RequirePlatformRole.class), "查询租户列表必须要求平台角色");
        assertNotNull(get.getAnnotation(RequirePlatformRole.class), "查询租户详情必须要求平台角色");
        assertNotNull(update.getAnnotation(RequirePlatformRole.class), "更新租户必须要求平台角色");
        assertNotNull(delete.getAnnotation(RequirePlatformRole.class), "删除租户必须要求平台角色");
    }

    @Test
    void memberManagementShouldRequireTenantRole() throws Exception {
        Method add = TenantController.class.getMethod("addMember", String.class, TenantMemberAddReq.class);
        Method members = TenantController.class.getMethod("listMembers", String.class);
        Method roleUpdate = TenantController.class.getMethod("updateMemberRole", String.class, String.class,
                TenantMemberRoleUpdateReq.class);
        Method remove = TenantController.class.getMethod("removeMember", String.class, String.class);
        Method switchTenant = TenantController.class.getMethod("switchTenant", String.class);

        assertEquals(2, requireTenantRole(add).minRole(), "新增成员要求 ADMIN(2) 及以上");
        assertEquals(3, requireTenantRole(members).minRole(), "查询成员要求任意成员(3)");
        assertEquals(1, requireTenantRole(roleUpdate).minRole(), "调整角色仅 OWNER(1)");
        assertEquals(2, requireTenantRole(remove).minRole(), "移除成员要求 ADMIN(2) 及以上");
        assertEquals(3, requireTenantRole(switchTenant).minRole(), "切换租户要求任意成员(3)");
    }

    @Test
    void memberEndpointsShouldNotExposePlatformRoleOnInternalController() {
        assertTrue(InternalTenantController.class.isAnnotationPresent(RestController.class));
        RequestMapping mapping = InternalTenantController.class.getAnnotation(RequestMapping.class);
        assertNotNull(mapping);
        assertEquals("/api/v1/internal/tenants", mapping.value()[0]);
    }

    @Test
    void selfServiceEndpointShouldNotRequirePlatformRole() throws Exception {
        Method selfService = TenantController.class.getMethod("selfServiceCreateTenant", TenantCreateReq.class);

        // Implements [T2]：自助开通仅需登录态，不得携带 @RequirePlatformRole
        assertNull(selfService.getAnnotation(RequirePlatformRole.class),
                "自助开通端点不得要求平台角色");
        PostMapping postMapping = selfService.getAnnotation(PostMapping.class);
        assertNotNull(postMapping, "自助开通端点必须为 POST");
        assertEquals("/self-service", postMapping.value()[0]);

        // 回归护栏：既有平台创建租户路径仍要求平台角色（不得削弱）
        assertNotNull(TenantController.class.getMethod("createTenant", TenantCreateReq.class)
                .getAnnotation(RequirePlatformRole.class), "创建租户必须仍要求平台角色");
    }

    private RequireTenantRole requireTenantRole(Method method) {
        RequireTenantRole annotation = method.getAnnotation(RequireTenantRole.class);
        assertNotNull(annotation, method.getName() + " 必须携带 @RequireTenantRole");
        return annotation;
    }
}

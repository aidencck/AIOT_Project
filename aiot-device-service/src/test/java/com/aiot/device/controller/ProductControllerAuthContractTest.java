package com.aiot.device.controller;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.security.PlatformRoleService;
import com.aiot.common.security.RequestUserContext;
import com.aiot.common.security.RequirePlatformRole;
import com.aiot.common.security.RequirePlatformRoleAspect;
import com.aiot.device.dto.ProductReq;
import org.aspectj.lang.JoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * ProductController 平台角色授权契约与越权回归测试（审计项 M1）。
 *
 * <p>机械覆盖：产品目录（平台目录域）全部端点（含只读）必须携带 {@link RequirePlatformRole}；
 * 并在方法执行前由 {@link RequirePlatformRoleAspect} fail-closed 拒绝无平台角色的登录用户（越权）。
 * 只读端点受控依据：同域平台目录 {@link TenantController} 的查询端点亦受 {@link RequirePlatformRole} 保护。</p>
 */
class ProductControllerAuthContractTest {

    @AfterEach
    void clean() {
        RequestUserContext.remove();
    }

    @Test
    void productEndpointsShouldRequirePlatformRole() throws Exception {
        Method create = ProductController.class.getMethod("createProduct", ProductReq.class);
        Method list = ProductController.class.getMethod("listProducts");
        Method get = ProductController.class.getMethod("getProduct", String.class);
        Method delete = ProductController.class.getMethod("deleteProduct", String.class);
        Method updateThingModel = ProductController.class.getMethod("updateThingModel", String.class, String.class);

        assertNotNull(create.getAnnotation(RequirePlatformRole.class), "创建产品必须要求平台角色");
        assertNotNull(list.getAnnotation(RequirePlatformRole.class), "查询产品列表必须要求平台角色");
        assertNotNull(get.getAnnotation(RequirePlatformRole.class), "查询产品详情必须要求平台角色");
        assertNotNull(delete.getAnnotation(RequirePlatformRole.class), "删除产品必须要求平台角色");
        assertNotNull(updateThingModel.getAnnotation(RequirePlatformRole.class), "更新物模型必须要求平台角色");
    }

    @Test
    void shouldRejectUnauthenticatedUser() throws Exception {
        RequirePlatformRoleAspect aspect = newAspect(Boolean.FALSE);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aspect.before(mock(JoinPoint.class), annotation("getProduct")));
        assertEquals(ResultCode.UNAUTHORIZED, ex.getResultCode());
    }

    @Test
    void shouldRejectNonPlatformRoleUser() throws Exception {
        RequirePlatformRoleAspect aspect = newAspect(Boolean.FALSE);

        RequestUserContext.set(new RequestUserContext.UserInfo("u-1", "13800000000"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aspect.before(mock(JoinPoint.class), annotation("listProducts")));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void shouldAllowPlatformRoleUser() throws Exception {
        RequirePlatformRoleAspect aspect = newAspect(Boolean.TRUE);

        RequestUserContext.set(new RequestUserContext.UserInfo("u-admin", "13800000001"));

        assertDoesNotThrow(() -> aspect.before(mock(JoinPoint.class), annotation("deleteProduct")));
    }

    private RequirePlatformRoleAspect newAspect(boolean platformAdmin) {
        PlatformRoleService platformRoleService = mock(PlatformRoleService.class);
        when(platformRoleService.isPlatformAdmin(org.mockito.ArgumentMatchers.anyString())).thenReturn(platformAdmin);
        return new RequirePlatformRoleAspect(platformRoleService);
    }

    private RequirePlatformRole annotation(String methodName) throws Exception {
        Method method = method(methodName);
        return method.getAnnotation(RequirePlatformRole.class);
    }

    private Method method(String methodName) throws Exception {
        return switch (methodName) {
            case "createProduct" -> ProductController.class.getMethod("createProduct", ProductReq.class);
            case "listProducts" -> ProductController.class.getMethod("listProducts");
            case "getProduct" -> ProductController.class.getMethod("getProduct", String.class);
            case "deleteProduct" -> ProductController.class.getMethod("deleteProduct", String.class);
            case "updateThingModel" -> ProductController.class.getMethod("updateThingModel", String.class, String.class);
            default -> throw new IllegalArgumentException("unknown method: " + methodName);
        };
    }
}

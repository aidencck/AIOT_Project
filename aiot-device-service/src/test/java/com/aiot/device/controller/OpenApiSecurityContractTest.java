package com.aiot.device.controller;

import com.aiot.common.config.OpenApiConfig;
import com.aiot.device.dto.ProvisionReq;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * OpenAPI 鉴权契约反射测试（T-DOC-2）。
 *
 * <p>断言受保护的用户侧 Controller 均声明类级 {@code @SecurityRequirement}（复用 OpenApiConfig 安全方案名），
 * 并断言网关公开白名单方法以 {@code @Operation(security = {})} 标注为免鉴权。</p>
 */
class OpenApiSecurityContractTest {

    /** 需 Bearer JWT 鉴权的用户侧 Controller（Internal* 内部接口以 @Hidden 从文档中排除）。 */
    private static final Class<?>[] PROTECTED_CONTROLLERS = {
            DeviceController.class,
            ProductController.class,
            TenantController.class,
            ProvisionController.class,
            DeviceCommandController.class,
            DeviceShadowController.class,
            DeviceTelemetryController.class,
            OtaController.class,
            AdminConsoleController.class,
            AdminUiController.class
    };

    @Test
    void protectedControllersShouldDeclareClassLevelSecurityRequirement() {
        for (Class<?> controller : PROTECTED_CONTROLLERS) {
            SecurityRequirement requirement = controller.getAnnotation(SecurityRequirement.class);
            assertNotNull(requirement, controller.getSimpleName() + " 缺少类级 @SecurityRequirement");
            assertEquals(OpenApiConfig.SECURITY_SCHEME_NAME, requirement.name(),
                    controller.getSimpleName() + " 的 @SecurityRequirement 应引用统一安全方案名");
        }
    }

    @Test
    void gatewayPublicMethodShouldDeclareEmptySecurity() throws Exception {
        Method exchangeToken = ProvisionController.class.getMethod("exchangeToken", ProvisionReq.class);
        Operation operation = exchangeToken.getAnnotation(Operation.class);
        assertNotNull(operation, "exchangeToken 缺少 @Operation 注解");
        assertEquals(0, operation.security().length,
                "公开白名单方法 exchangeToken 应以 @Operation(security = {}) 标注免鉴权");
    }
}

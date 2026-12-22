package com.aiot.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.junit.jupiter.api.Test;
import org.springdoc.core.customizers.OpenApiCustomizer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * OpenApiConfig 新增 Customizer 的契约测试：直接构造 {@link OpenAPI} 模型并调用 customizer，
 * 断言 T-DOC-1（标准错误响应 + Result schema）、T-DOC-3（写幂等头）、T-DOC-2 补偿（公开端点清除鉴权）。
 */
class OpenApiCustomizerContractTest {

    private static final List<String> STANDARD_ERROR_CODES = List.of("429", "500", "503", "504");

    private final OpenApiConfig config = new OpenApiConfig();

    private OpenAPI buildOpenApi() {
        OpenAPI openApi = new OpenAPI();
        openApi.setComponents(new Components());
        Paths paths = new Paths();
        paths.addPathItem("/api/v1/demo", new PathItem()
                .get(new Operation().responses(new ApiResponses()))
                .post(new Operation().responses(new ApiResponses())));
        paths.addPathItem("/api/v1/users/login", new PathItem()
                .post(new Operation().responses(new ApiResponses()).addSecurityItem(OpenApiConfig.bearerRequirement())));
        openApi.setPaths(paths);
        return openApi;
    }

    @Test
    void standardErrorResponsesShouldBeInjectedForEveryOperation() {
        OpenAPI openApi = buildOpenApi();
        OpenApiCustomizer customizer = config.standardErrorResponsesCustomizer();
        customizer.customise(openApi);

        PathItem pathItem = openApi.getPaths().get("/api/v1/demo");
        for (Operation operation : pathItem.readOperations()) {
            assertNotNull(operation.getResponses());
            for (String code : STANDARD_ERROR_CODES) {
                assertTrue(operation.getResponses().containsKey(code), "缺少标准错误响应 " + code);
                String ref = operation.getResponses().get(code).getContent()
                        .get("application/json").getSchema().get$ref();
                assertEquals("#/components/schemas/Result", ref, "错误响应 " + code + " 未引用 Result schema");
            }
        }
        assertNotNull(openApi.getComponents());
        assertTrue(openApi.getComponents().getSchemas().containsKey("Result"), "缺少 Result 组件 schema");
    }

    @Test
    void standardErrorResponsesShouldNotOverwriteExistingResponse() {
        OpenAPI openApi = new OpenAPI().components(new Components());
        Operation post = new Operation().responses(new ApiResponses()
                .addApiResponse("429", new ApiResponse().description("自定义 429")));
        openApi.setPaths(new Paths().addPathItem("/x", new PathItem().post(post)));

        config.standardErrorResponsesCustomizer().customise(openApi);

        assertEquals("自定义 429", post.getResponses().get("429").getDescription(), "已声明的同码响应不应被覆盖");
        assertTrue(post.getResponses().containsKey("500"));
    }

    @Test
    void idempotencyKeyShouldBeInjectedForWriteMethodsOnly() {
        OpenAPI openApi = buildOpenApi();
        config.writeIdempotencyHeaderCustomizer().customise(openApi);

        Operation post = openApi.getPaths().get("/api/v1/demo").getPost();
        Operation get = openApi.getPaths().get("/api/v1/demo").getGet();

        assertTrue(hasHeader(post, OpenApiConfig.IDEMPOTENCY_KEY_HEADER), "POST 应注入 Idempotency-Key");
        assertFalse(hasHeader(get, OpenApiConfig.IDEMPOTENCY_KEY_HEADER), "GET 不应注入 Idempotency-Key");

        Parameter injected = post.getParameters().stream()
                .filter(parameter -> OpenApiConfig.IDEMPOTENCY_KEY_HEADER.equals(parameter.getName()))
                .findFirst().orElseThrow();
        assertEquals("header", injected.getIn());
        assertFalse(injected.getRequired(), "幂等键应为可选");
    }

    @Test
    void idempotencyKeyShouldNotBeDuplicated() {
        OpenAPI openApi = buildOpenApi();
        Operation post = openApi.getPaths().get("/api/v1/demo").getPost();

        config.writeIdempotencyHeaderCustomizer().customise(openApi);
        config.writeIdempotencyHeaderCustomizer().customise(openApi);

        long count = post.getParameters().stream()
                .filter(parameter -> OpenApiConfig.IDEMPOTENCY_KEY_HEADER.equalsIgnoreCase(parameter.getName()))
                .count();
        assertEquals(1, count, "重复执行不应重复注入同名参数");
    }

    @Test
    void gatewayPublicEndpointsShouldHaveSecurityCleared() {
        OpenAPI openApi = buildOpenApi();
        config.gatewayPublicEndpointsSecurityCustomizer().customise(openApi);

        Operation login = openApi.getPaths().get("/api/v1/users/login").getPost();
        assertNotNull(login.getSecurity());
        assertTrue(login.getSecurity().isEmpty(), "公开端点应清除鉴权要求");

        Operation demo = openApi.getPaths().get("/api/v1/demo").getGet();
        assertNull(demo.getSecurity(), "非公开端点不应被改动");
    }

    private static boolean hasHeader(Operation operation, String name) {
        return operation.getParameters() != null && operation.getParameters().stream()
                .anyMatch(parameter -> name.equalsIgnoreCase(parameter.getName()));
    }
}

package com.aiot.common.config;

import com.aiot.common.api.Result;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * 统一 OpenAPI 鉴权方案 + 标准契约补齐。
 *
 * <p>1）注册 Bearer JWT SecurityScheme，供各服务 Swagger UI 填写 Token 调试受保护接口；
 * 不覆盖各服务的 @OpenAPIDefinition（title/version/description 由服务自身定义）。</p>
 * <p>2）通过 @ConditionalOnClass 保证无 springdoc 依赖的模块安全跳过。</p>
 * <p>3）在既有鉴权组件之外，补齐三类机器可读契约（T-DOC）：
 * <ul>
 *   <li>T-DOC-1：为所有 operation 注入标准传输层错误响应 429/500/503/504（响应体统一引用 {@code Result} schema）；</li>
 *   <li>T-DOC-3：为写方法（POST/PUT/PATCH/DELETE）注入 {@code Idempotency-Key} 请求头参数；</li>
 *   <li>T-DOC-2：纠正网关公开白名单端点的鉴权标注（springdoc 2.5.0 限制的补偿，见下方说明）。</li>
 * </ul>
 * </p>
 */
@Configuration
@ConditionalOnClass(name = "org.springdoc.core.customizers.OpenApiCustomizer")
public class OpenApiConfig {

    public static final String SECURITY_SCHEME_NAME = "bearerAuth";

    /** 写幂等请求头名称，SSOT 对齐 {@code IdempotencyKeyFilter} 默认值（见 docs/adr/0006-write-idempotency-key-contract.md）。 */
    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    /** 统一响应体 schema 组件引用（由 {@link Result} 反射生成）。 */
    private static final String RESULT_SCHEMA_REF = "#/components/schemas/Result";

    /**
     * 标准传输层错误响应码 → 文案。文案 SSOT = docs/api_error_codes.md（由 ResultCode 派生）：
     * 429=请求过于频繁请稍后重试 / 500=操作失败 / 503=服务暂时不可用请稍后重试 / 504=网关请求超时。
     */
    private static final Map<String, String> STANDARD_ERROR_RESPONSES = Map.of(
            "429", "请求过于频繁，请稍后重试",
            "500", "操作失败",
            "503", "服务暂时不可用，请稍后重试",
            "504", "网关请求超时"
    );

    /** 写方法集合，仅这些方法需要写幂等键。 */
    private static final Set<PathItem.HttpMethod> WRITE_METHODS = Set.of(
            PathItem.HttpMethod.POST,
            PathItem.HttpMethod.PUT,
            PathItem.HttpMethod.PATCH,
            PathItem.HttpMethod.DELETE
    );

    /**
     * 服务侧公开（免鉴权）API 路径。SSOT = aiot-gateway 的 {@code GatewaySecurityConfig.BASE_WHITELIST}；
     * 此处仅登记覆盖本模块的服务侧公开端点，用于纠正「类级 @SecurityRequirement 无法按方法清除」的 springdoc 限制。
     */
    private static final Set<String> PUBLIC_API_PATHS = Set.of(
            "/api/v1/users/login",
            "/api/v1/users/register",
            "/api/v1/provision/exchange"
    );

    @Bean
    public OpenApiCustomizer bearerSecurityCustomizer() {
        return openApi -> openApi.getComponents()
                .addSecuritySchemes(SECURITY_SCHEME_NAME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("使用登录接口 /api/v1/users/login 获取的 JWT Token"));
    }

    /**
     * 供需要鉴权的接口在 @Operation(security = @SecurityRequirement(name = OpenApiConfig.SECURITY_SCHEME_NAME))
     * 中引用，避免魔法字符串散落。
     */
    public static SecurityRequirement bearerRequirement() {
        return new SecurityRequirement().addList(SECURITY_SCHEME_NAME);
    }

    /**
     * T-DOC-1：为所有 operation 注入标准传输层错误响应 429/500/503/504，响应体统一引用 {@code Result} schema。
     *
     * <p>幂等：若 operation 已声明同码响应则不覆盖。components 为空时先行初始化。</p>
     */
    @Bean
    public OpenApiCustomizer standardErrorResponsesCustomizer() {
        return openApi -> {
            registerResultSchema(openApi);
            forEachOperation(openApi, (httpMethod, operation) -> {
                ApiResponses responses = operation.getResponses();
                if (responses == null) {
                    responses = new ApiResponses();
                    operation.setResponses(responses);
                }
                for (Map.Entry<String, String> entry : STANDARD_ERROR_RESPONSES.entrySet()) {
                    if (responses.get(entry.getKey()) != null) {
                        continue;
                    }
                    responses.addApiResponse(entry.getKey(), new ApiResponse()
                            .description(entry.getValue())
                            .content(new Content().addMediaType("application/json",
                                    new MediaType().schema(new Schema<>().$ref(RESULT_SCHEMA_REF)))));
                }
            });
        };
    }

    /**
     * T-DOC-3：为写方法（POST/PUT/PATCH/DELETE）的 operation 注入 {@code Idempotency-Key} 请求头参数。
     *
     * <p>GET 等只读方法不注入；已存在同名参数则不重复注入（幂等）。</p>
     */
    @Bean
    public OpenApiCustomizer writeIdempotencyHeaderCustomizer() {
        return openApi -> forEachOperation(openApi, (httpMethod, operation) -> {
            if (!WRITE_METHODS.contains(httpMethod) || hasParameter(operation, IDEMPOTENCY_KEY_HEADER)) {
                return;
            }
            operation.addParametersItem(new HeaderParameter()
                    .name(IDEMPOTENCY_KEY_HEADER)
                    .in("header")
                    .required(false)
                    .description("写幂等键：同一键重放返回首次结果（见 ADR-0006 write-idempotency-key-contract）")
                    .schema(new StringSchema()));
        });
    }

    /**
     * T-DOC-2 补偿：清除网关公开白名单端点的鉴权要求，避免公开接口被误标需鉴权。
     *
     * <p>依据（springdoc 2.5.0 实测，见 OpenApiCustomizerContractTest）：类级 @SecurityRequirement 会传播到
     * 各 operation（{@code SecurityService#getSecurityRequirements(handlerMethod)} 合并类级与方法级），
     * 但方法级 {@code @Operation(security = {})} / {@code @SecurityRequirements} 只能「追加」而无法「清除」类级要求。
     * 因此在 OpenApiCustomizer 末端按公开路径显式清空 security（OpenApiCustomizer 在全部 operation 构建完成后执行）。</p>
     */
    @Bean
    public OpenApiCustomizer gatewayPublicEndpointsSecurityCustomizer() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            for (String publicPath : PUBLIC_API_PATHS) {
                PathItem pathItem = openApi.getPaths().get(publicPath);
                if (pathItem == null) {
                    continue;
                }
                pathItem.readOperationsMap().values().forEach(operation -> operation.setSecurity(new ArrayList<>()));
            }
        };
    }

    /**
     * 以 {@link Result} 反射生成统一响应体 schema 并注册为组件 {@code Result}。
     * components 为 null 时先初始化为 {@code new Components()}。
     */
    private static void registerResultSchema(OpenAPI openApi) {
        Map<String, Schema> schemas = ModelConverters.getInstance().readAll(Result.class);
        Components components = openApi.getComponents();
        if (components == null) {
            components = new Components();
            openApi.setComponents(components);
        }
        schemas.forEach(components::addSchemas);
    }

    /**
     * 遍历 OpenAPI 中全部（路径, HTTP 方法 → operation）对，方法为 null 的 operation 跳过。
     */
    private static void forEachOperation(OpenAPI openApi, BiConsumer<PathItem.HttpMethod, Operation> consumer) {
        if (openApi.getPaths() == null) {
            return;
        }
        openApi.getPaths().values().forEach(pathItem -> {
            if (pathItem == null) {
                return;
            }
            pathItem.readOperationsMap().forEach((httpMethod, operation) -> {
                if (operation != null) {
                    consumer.accept(httpMethod, operation);
                }
            });
        });
    }

    private static boolean hasParameter(Operation operation, String name) {
        List<io.swagger.v3.oas.models.parameters.Parameter> parameters = operation.getParameters();
        return parameters != null && parameters.stream()
                .anyMatch(parameter -> name.equalsIgnoreCase(parameter.getName()));
    }
}

package com.aiot.gateway.error;

import com.aiot.common.api.ResultCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * 网关全局异常兜底（T-API-13 / ADR-0012）：把网关自身抛出的传输层异常统一为 {@code Result} JSON。
 *
 * <p>问题背景：WebFlux 网关不加载 servlet 侧的 {@code @RestControllerAdvice}，Spring Cloud Gateway
 * 在「无路由命中（404）」「下游不可达（503）」「下游超时（504）」「内部异常（500）」时会返回
 * Spring Boot 默认错误体或裸状态码，与下游服务的 {@code {code,message,data}} 契约不一致。</p>
 *
 * <p>实现方式：本类实现 {@link ErrorWebExceptionHandler}。Spring Boot 的
 * {@code ErrorWebFluxAutoConfiguration} 对该 Bean 使用 {@code @ConditionalOnMissingBean}，
 * 因此注册本 Bean 即整体替换默认处理器，网关所有未捕获异常统一走此契约。</p>
 */
@Component
@Order(-2)
public class GatewayErrorWebExceptionHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GatewayErrorWebExceptionHandler.class);

    private final ObjectMapper objectMapper;

    public GatewayErrorWebExceptionHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        ServerHttpResponse response = exchange.getResponse();
        // 响应已提交（例如下游已回吐部分内容）时不可再改写，交回框架默认处理
        if (response.isCommitted()) {
            return Mono.error(ex);
        }

        HttpStatus status = resolveStatus(ex);
        ResultCode resultCode = GatewayErrorResponses.resolveResultCode(status);
        log.warn("Gateway error contract: path={}, status={}, ex={}",
                exchange.getRequest().getURI().getPath(), status.value(), ex.toString());

        response.setStatusCode(status);
        return GatewayErrorResponses.write(response, objectMapper, resultCode);
    }

    private HttpStatus resolveStatus(Throwable ex) {
        if (ex instanceof ResponseStatusException rse) {
            HttpStatus resolved = HttpStatus.resolve(rse.getStatusCode().value());
            if (resolved != null) {
                return resolved;
            }
        }
        // 熔断过滤器在下游返回配置的失败状态码时抛出 CircuitBreakerStatusCodeException（HttpStatusCodeException 子类）
        if (ex instanceof org.springframework.web.client.HttpStatusCodeException hsce) {
            HttpStatus resolved = HttpStatus.resolve(hsce.getStatusCode().value());
            if (resolved != null) {
                return resolved;
            }
        }
        if (ex instanceof java.util.concurrent.TimeoutException || isNettyTimeout(ex)) {
            return HttpStatus.GATEWAY_TIMEOUT;
        }
        if (ex instanceof java.net.ConnectException) {
            return HttpStatus.SERVICE_UNAVAILABLE;
        }
        // 熔断器打开（未配置 fallbackUri）时 Resilience4j 抛出 CallNotPermittedException → 服务暂时不可用
        if (isCircuitOpen(ex)) {
            return HttpStatus.SERVICE_UNAVAILABLE;
        }
        if (ex instanceof org.springframework.cloud.gateway.support.NotFoundException) {
            return HttpStatus.NOT_FOUND;
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }

    private boolean isNettyTimeout(Throwable ex) {
        String name = ex.getClass().getName();
        return "io.netty.handler.timeout.ReadTimeoutException".equals(name)
                || "io.netty.handler.timeout.TimeoutException".equals(name);
    }

    private boolean isCircuitOpen(Throwable ex) {
        return "io.github.resilience4j.circuitbreaker.CallNotPermittedException"
                .equals(ex.getClass().getName());
    }
}

package com.aiot.gateway.error;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.reactivestreams.Publisher;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * 网关错误响应装饰器（T-API-13 / ADR-0012）：把路由过滤器直接产生的「空体错误响应」统一为 {@code Result} JSON。
 *
 * <p>问题背景：{@code RequestRateLimiter} 在限流拒绝时直接 {@code setStatusCode(429) + setComplete()}，
 * 不抛出异常，因此不会进入 {@link GatewayErrorWebExceptionHandler}（异常兜底）。客户端拿到的是
 * 裸 429 + 空响应体，与统一契约不一致。本过滤器以最高优先级包裹响应，在「错误状态码 + 空体」时
 * 补齐 {@code {code,message,data}} 契约。</p>
 *
 * <p>只改写空体错误响应：下游服务返回的正常/错误结果体（已 {@code writeWith}）原样透传，不被覆盖。</p>
 */
@Component
public class GatewayErrorResponseGlobalFilter implements GlobalFilter, Ordered {

    private final ObjectMapper objectMapper;

    public GatewayErrorResponseGlobalFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public int getOrder() {
        // 最高优先级：确保装饰器先于路由过滤器（限流/熔断/转发）安装到响应上
        return Ordered.HIGHEST_PRECEDENCE;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpResponseDecorator decorator = new ServerHttpResponseDecorator(exchange.getResponse()) {

            private boolean bodyWritten = false;

            @Override
            public Mono<Void> writeWith(Publisher<? extends DataBuffer> body) {
                bodyWritten = true;
                return super.writeWith(body);
            }

            @Override
            public Mono<Void> setComplete() {
                if (shouldWrapEmptyError()) {
                    return GatewayErrorResponses.write(
                            this, objectMapper, GatewayErrorResponses.resolveResultCode(getStatusCode()));
                }
                return super.setComplete();
            }

            private boolean shouldWrapEmptyError() {
                HttpStatusCode status = getStatusCode();
                return !bodyWritten && status != null && status.isError();
            }
        };
        return chain.filter(exchange.mutate().response(decorator).build());
    }
}

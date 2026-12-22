package com.aiot.gateway.error;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.net.ConnectException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 网关错误契约单测（T-API-13 / ADR-0012）。
 *
 * <p>断言网关自身产生的传输层错误（404/500/503/504 异常兜底 + 429 限流空体）均返回统一的
 * {@code {code,message,data}} 契约，且不覆盖下游已有的非空响应体。</p>
 */
class GatewayErrorContractTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final GatewayErrorWebExceptionHandler handler = new GatewayErrorWebExceptionHandler(objectMapper);

    private final GatewayErrorResponseGlobalFilter filter = new GatewayErrorResponseGlobalFilter(objectMapper);

    private JsonNode handleAndParse(Throwable ex) throws Exception {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/devices").build());
        handler.handle(exchange, ex).block();
        return objectMapper.readTree(exchange.getResponse().getBodyAsString().block());
    }

    @Test
    void exceptionHandlerShouldReturnUnified404ForNoRoute() throws Exception {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/nope").build());
        handler.handle(exchange, new ResponseStatusException(HttpStatus.NOT_FOUND)).block();

        assertEquals(404, exchange.getResponse().getStatusCode().value());
        JsonNode json = objectMapper.readTree(exchange.getResponse().getBodyAsString().block());
        assertEquals(404, json.get("code").asInt());
        assertEquals("资源不存在", json.get("message").asText());
        assertTrue(json.get("data").isNull());
    }

    @Test
    void exceptionHandlerShouldReturnUnified504ForTimeout() throws Exception {
        JsonNode json = handleAndParse(new TimeoutException("read timeout"));
        assertEquals(504, json.get("code").asInt());
        assertEquals("网关请求超时", json.get("message").asText());
    }

    @Test
    void exceptionHandlerShouldReturnUnified503ForConnectException() throws Exception {
        JsonNode json = handleAndParse(new ConnectException("connection refused"));
        assertEquals(503, json.get("code").asInt());
        assertEquals("服务暂时不可用，请稍后重试", json.get("message").asText());
    }

    @Test
    void exceptionHandlerShouldReturnUnified503WhenCircuitBreakerOpen() throws Exception {
        io.github.resilience4j.circuitbreaker.CircuitBreaker circuitBreaker =
                io.github.resilience4j.circuitbreaker.CircuitBreaker.ofDefaults("unitTest");
        Throwable ex = io.github.resilience4j.circuitbreaker.CallNotPermittedException
                .createCallNotPermittedException(circuitBreaker);

        JsonNode json = handleAndParse(ex);
        assertEquals(503, json.get("code").asInt());
        assertEquals("服务暂时不可用，请稍后重试", json.get("message").asText());
    }

    @Test
    void exceptionHandlerShouldMapHttpStatusCodeExceptionByItsStatus() throws Exception {
        Throwable ex = org.springframework.web.client.HttpServerErrorException.create(
                HttpStatus.SERVICE_UNAVAILABLE, "breaker", null, null, null);

        JsonNode json = handleAndParse(ex);
        assertEquals(503, json.get("code").asInt());
    }

    @Test
    void exceptionHandlerShouldReturnUnified500ForGenericException() throws Exception {
        JsonNode json = handleAndParse(new RuntimeException("boom"));
        assertEquals(500, json.get("code").asInt());
        assertEquals("操作失败", json.get("message").asText());
    }

    @Test
    void responseFilterShouldWrapEmpty429IntoResultContract() throws Exception {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/auth/login").build());

        filter.filter(exchange, ex -> {
            ex.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
            return ex.getResponse().setComplete();
        }).block();

        assertEquals(429, exchange.getResponse().getStatusCode().value());
        JsonNode json = objectMapper.readTree(exchange.getResponse().getBodyAsString().block());
        assertEquals(429, json.get("code").asInt());
        assertEquals("请求过于频繁，请稍后重试", json.get("message").asText());
    }

    @Test
    void responseFilterShouldNotOverwriteNonEmptyBody() throws Exception {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/devices").build());
        String downstream = "{\"code\":200,\"message\":\"操作成功\",\"data\":{\"id\":1}}";

        filter.filter(exchange, ex -> {
            ex.getResponse().setStatusCode(HttpStatus.OK);
            DataBuffer buffer = ex.getResponse().bufferFactory().wrap(downstream.getBytes(StandardCharsets.UTF_8));
            return ex.getResponse().writeWith(Mono.just(buffer));
        }).block();

        assertEquals(downstream, exchange.getResponse().getBodyAsString().block());
    }
}

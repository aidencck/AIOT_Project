package com.aiot.gateway.error;

import com.aiot.common.api.Result;
import com.aiot.common.api.ResultCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

/**
 * 网关错误响应的统一契约工具（T-API-13 / ADR-0012）。
 *
 * <p>网关自身产生的传输层错误（429 限流 / 503 熔断 / 504 超时 / 404 无路由 / 500）必须与
 * 下游服务保持同一 {@code {code,message,data}} 契约，避免客户端拿到裸状态码或 Spring
 * 默认错误体。此处集中「状态码 → ResultCode」映射与 JSON 序列化，供异常处理器与响应装饰器复用。</p>
 */
final class GatewayErrorResponses {

    private GatewayErrorResponses() {
    }

    /**
     * 将 HTTP 状态码映射为统一的传输语义码（<1000，code == HTTP 状态码），未覆盖的按 5xx 归为 FAILED。
     */
    static ResultCode resolveResultCode(HttpStatusCode statusCode) {
        HttpStatus status = HttpStatus.resolve(statusCode.value());
        if (status == null) {
            return ResultCode.FAILED;
        }
        return switch (status) {
            case NOT_FOUND -> ResultCode.RESOURCE_NOT_FOUND;
            case METHOD_NOT_ALLOWED -> ResultCode.METHOD_NOT_ALLOWED;
            case UNAUTHORIZED -> ResultCode.UNAUTHORIZED;
            case FORBIDDEN -> ResultCode.FORBIDDEN;
            case BAD_REQUEST -> ResultCode.VALIDATE_FAILED;
            case TOO_MANY_REQUESTS -> ResultCode.TOO_MANY_REQUESTS;
            case SERVICE_UNAVAILABLE -> ResultCode.SERVICE_UNAVAILABLE;
            case GATEWAY_TIMEOUT -> ResultCode.GATEWAY_TIMEOUT;
            default -> ResultCode.FAILED;
        };
    }

    /**
     * 以统一 Result 契约写出响应体（设置 JSON 内容类型并写入字节）。
     */
    static Mono<Void> write(ServerHttpResponse response, ObjectMapper objectMapper, ResultCode resultCode) {
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().remove("Content-Length");
        byte[] body = toJsonBytes(objectMapper, resultCode);
        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }

    /**
     * 将错误码序列化为统一 Result 字节；序列化异常时退化为手写 JSON，保证响应体始终可解析。
     */
    static byte[] toJsonBytes(ObjectMapper objectMapper, ResultCode resultCode) {
        try {
            return objectMapper.writeValueAsBytes(Result.fail(resultCode));
        } catch (JsonProcessingException ex) {
            return ("{\"code\":" + resultCode.getCode()
                    + ",\"message\":\"" + resultCode.getMessage() + "\",\"data\":null}")
                    .getBytes(StandardCharsets.UTF_8);
        }
    }
}

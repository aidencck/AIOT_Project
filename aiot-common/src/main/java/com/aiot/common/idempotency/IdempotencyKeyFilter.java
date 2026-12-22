package com.aiot.common.idempotency;

import com.aiot.common.api.Result;
import com.aiot.common.api.ResultCode;
import com.aiot.common.config.RedisUtils;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 统一写幂等过滤器（Idempotency-Key）。
 *
 * <p>仅当客户端主动携带 {@code Idempotency-Key} 请求头且为写方法（POST/PUT/PATCH/DELETE）
 * 时启用幂等保护：以 Redis {@code SETNX} 原子占用键，重复请求直接返回 409 + 业务码 40902，
 * 不进入业务链路；未携带键或非写方法时 100% 透传（零 Redis 交互），保证向后兼容。</p>
 *
 * <p>与 {@code TraceIdFilter} 同域的 servlet 过滤器：排在 {@code HIGHEST_PRECEDENCE + 10}，
 * 保证日志已注入 traceId。置于 {@code com.aiot.common}，各业务服务经
 * {@code @ComponentScan("com.aiot.common")} 自动装配；网关（WebFlux）不扫描该包，天然不生效。</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class IdempotencyKeyFilter extends OncePerRequestFilter {

    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");
    private static final String CLAIM_VALUE = "1";
    private static final String MODULE = "api";
    private static final String ENTITY = "idem";

    private final RedisUtils redisUtils;
    private final ObjectMapper objectMapper;

    @Value("${aiot.idempotency.enabled:true}")
    private boolean enabled = true;

    @Value("${aiot.idempotency.header:Idempotency-Key}")
    private String headerName = "Idempotency-Key";

    @Value("${aiot.idempotency.ttl-seconds:1800}")
    private long ttlSeconds = 1800;

    public IdempotencyKeyFilter(RedisUtils redisUtils, ObjectMapper objectMapper) {
        this.redisUtils = redisUtils;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain)
            throws ServletException, IOException {
        // Implements [AC-3] 未启用 / 非写方法 / 未携带幂等键 → 完全透传，零 Redis 交互（向后兼容）
        // Implements [AC-5] aiot.idempotency.enabled=false → 全透传
        String idempotencyKey = request.getHeader(headerName);
        if (!enabled
                || !WRITE_METHODS.contains(request.getMethod())
                || !StringUtils.hasText(idempotencyKey)) {
            filterChain.doFilter(request, response);
            return;
        }

        // Implements [AC-6] 幂等键租户感知：经 RedisUtils.buildKey 生成（有租户上下文时附带租户前缀）
        String redisKey = redisUtils.buildKey(MODULE, ENTITY, idempotencyKey);

        // Implements [AC-1] 键未被占用 → 原子占用成功，继续执行后续链路
        // Implements [AC-7] TTL 由 aiot.idempotency.ttl-seconds 控制（默认 1800s）
        boolean claimed = redisUtils.setIfAbsentString(redisKey, CLAIM_VALUE, ttlSeconds, TimeUnit.SECONDS);
        if (!claimed) {
            // Implements [AC-2] 键已存在=重复请求 → 直接返回 409 + 业务码 40902，不进入链路
            writeReplay(response);
            return;
        }

        boolean release = false;
        try {
            filterChain.doFilter(request, response);
            // Implements [AC-4] 服务端错误（≥500）→ 释放键，允许客户端安全重试
            if (response.getStatus() >= HttpServletResponse.SC_INTERNAL_SERVER_ERROR) {
                release = true;
            }
        } catch (Exception e) {
            // Implements [AC-4] 链路抛异常 → 先释放键（finally）再向上传播
            release = true;
            throw e;
        } finally {
            if (release) {
                redisUtils.releaseIfHeld(redisKey, CLAIM_VALUE);
            }
        }
    }

    /**
     * 重复请求响应：HTTP 409 + 统一响应契约 {@link Result}（业务码 40902）。
     * 字面量 {@code "code":40902} 由 {@link ResultCode#IDEMPOTENT_REPLAY} 经 {@link ObjectMapper} 序列化得出。
     */
    private void writeReplay(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_CONFLICT);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(ResultCode.IDEMPOTENT_REPLAY)));
    }
}

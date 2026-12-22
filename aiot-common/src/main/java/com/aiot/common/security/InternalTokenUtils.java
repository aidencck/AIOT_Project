package com.aiot.common.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 内部令牌常量时间比较工具，避免时序侧信道攻击。
 *
 * <p>内部鉴权唯一实现：令牌最小长度阈值与「是否已配置」判定单源于此，
 * 供 {@code GatewayHeaderAuthInterceptor} 与 auth-service {@code InternalTokenAuthFilter} 复用，
 * 避免「两处各写 24」的口径分裂。</p>
 */
public final class InternalTokenUtils {

    /**
     * 内部令牌最小长度阈值（单源 SSOT）。
     * 配置缺失/空白或长度小于该阈值时一律 fail-closed（拒绝内部调用）。
     */
    public static final int MIN_TOKEN_LENGTH = 24;

    private InternalTokenUtils() {
    }

    /**
     * 判定内部令牌配置是否合规：非空白且去空白后长度 ≥ {@link #MIN_TOKEN_LENGTH}。
     *
     * @param token 配置读取到的内部令牌（可能为 null/空/过短）
     * @return 合规返回 true；否则 false（调用方应 fail-closed）
     */
    public static boolean isConfigured(String token) {
        return token != null && token.trim().length() >= MIN_TOKEN_LENGTH;
    }

    /**
     * 常量时间比较配置令牌与请求携带令牌，避免时序侧信道攻击。
     */
    public static boolean matches(String configured, String provided) {
        if (configured == null || provided == null) {
            return false;
        }
        return MessageDigest.isEqual(
                configured.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8));
    }
}

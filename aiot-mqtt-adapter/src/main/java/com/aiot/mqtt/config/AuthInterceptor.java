package com.aiot.mqtt.config;

import com.aiot.common.security.GatewayHeaderAuthInterceptor;
import org.springframework.stereotype.Component;

/**
 * mqtt-adapter 统一鉴权拦截器。
 *
 * <p>复用 aiot-common 的内部鉴权唯一实现（{@link GatewayHeaderAuthInterceptor}），
 * 并将 {@code /api/v1/mqtt/} 一并纳入内部校验前缀——该路径不在网关路由内，属内部入站，
 * 必须仍要求 {@code X-Internal-Token} 校验，故覆写 {@link #isInternalPath(String)}。</p>
 */
@Component
public class AuthInterceptor extends GatewayHeaderAuthInterceptor {

    // Implements [AC-3]：/api/v1/mqtt/ 为内部入站路径，纳入内部令牌校验
    @Override
    protected boolean isInternalPath(String uri) {
        return super.isInternalPath(uri) || (uri != null && uri.startsWith("/api/v1/mqtt/"));
    }
}

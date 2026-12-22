package com.aiot.data.config;

import com.aiot.common.security.GatewayHeaderAuthInterceptor;
import org.springframework.stereotype.Component;

/**
 * data-parser 统一鉴权拦截器。
 *
 * <p>复用 aiot-common 内部鉴权唯一实现：{@code /api/v1/internal/**} 端点由本拦截器统一保护，
 * 控制器不再做方法级 token 校验。</p>
 */
@Component
public class AuthInterceptor extends GatewayHeaderAuthInterceptor {
}

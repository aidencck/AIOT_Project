package com.aiot.mqtt.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.lang.NonNull;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Objects;

/**
 * mqtt-adapter WebMVC 配置：注册统一鉴权拦截器，覆盖所有 {@code /api/**} 路径。
 *
 * <p>此前 mqtt-adapter 无 WebMvcConfig，内部端点仅靠控制器内联 token 校验兜底；
 * 现统一收敛到 {@link AuthInterceptor}（内部鉴权唯一实现）。</p>
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final @NonNull AuthInterceptor authInterceptor;

    public WebMvcConfig(@NonNull AuthInterceptor authInterceptor) {
        this.authInterceptor = Objects.requireNonNull(authInterceptor, "authInterceptor must not be null");
    }

    @Override
    public void addInterceptors(@NonNull InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/**");
    }
}

package com.aiot.common.security;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.security.jwt.AiotJwtService;
import com.aiot.common.tenant.TenantContext;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 统一网关透传身份拦截器：
 * - 非 internal 接口：要求 X-User-Id 由网关透传
 * - internal 接口：要求 X-Internal-Token 校验通过
 *
 * <p>内部鉴权（令牌匹配 + 长度阈值）唯一实现复用 {@link InternalTokenUtils}。
 * 内部路径判定由 {@link #isInternalPath(String)} 抽出，子类可覆写以扩展内部前缀
 * （如 mqtt-adapter 需把 {@code /api/v1/mqtt/} 一并纳入内部校验）。</p>
 */
@Slf4j
public class GatewayHeaderAuthInterceptor implements HandlerInterceptor {

    private static final String USER_ID_HEADER = "X-User-Id";
    private static final String GLOBAL_USER_ID_HEADER = "X-Global-User-Id";
    private static final String USER_PHONE_HEADER = "X-User-Phone";
    private static final String TENANT_ID_HEADER = TenantContext.HEADER;
    private static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";
    private static final String AUTHORIZATION_HEADER = "Authorization";

    @Value("${aiot.internal.token:}")
    private String internalToken;

    @Value("${aiot.security.allow-direct-user-jwt:false}")
    private boolean allowDirectUserJwt;

    @Autowired(required = false)
    private AiotJwtService jwtService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (isInternalPath(request.getRequestURI())) {
            validateInternalToken(request);
            bindUserContextFromHeaders(request);
            return true;
        }

        String userId = request.getHeader(USER_ID_HEADER);
        if (!StringUtils.hasText(userId)) {
            if (tryBindUserContextFromJwt(request)) {
                return true;
            }
            log.warn("请求缺少网关透传用户身份: uri={}", request.getRequestURI());
            throw new BusinessException(ResultCode.UNAUTHORIZED, "缺少用户身份，请通过网关访问");
        }

        String phone = request.getHeader(USER_PHONE_HEADER);
        String tenantId = request.getHeader(TENANT_ID_HEADER);
        RequestUserContext.set(buildUserInfo(userId, request.getHeader(GLOBAL_USER_ID_HEADER), phone, tenantId));
        setTenantContext(tenantId);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        RequestUserContext.remove();
        // Implements [D4/W2.4]：请求结束同时清理租户上下文，防止线程池串租户
        TenantContext.clear();
    }

    /**
     * 内部鉴权路径判定（可覆写以扩展内部前缀）。
     * 默认仅 {@code /api/v1/internal/}；mqtt-adapter 等内部入站服务可覆写追加自有关联前缀。
     */
    protected boolean isInternalPath(String uri) {
        return uri != null && uri.startsWith("/api/v1/internal/");
    }

    // Implements [AC-1]：令牌配置缺失/过短或请求令牌不匹配一律 fail-closed，令牌口径单源 InternalTokenUtils
    private void validateInternalToken(HttpServletRequest request) {
        String providedInternalToken = request.getHeader(INTERNAL_TOKEN_HEADER);
        if (!InternalTokenUtils.isConfigured(internalToken)
                || !StringUtils.hasText(providedInternalToken)
                || !InternalTokenUtils.matches(internalToken.trim(), providedInternalToken.trim())) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "内部调用鉴权失败");
        }
    }

    private void bindUserContextFromHeaders(HttpServletRequest request) {
        String userId = request.getHeader(USER_ID_HEADER);
        if (!StringUtils.hasText(userId)) {
            return;
        }
        String phone = request.getHeader(USER_PHONE_HEADER);
        String tenantId = request.getHeader(TENANT_ID_HEADER);
        RequestUserContext.set(buildUserInfo(userId, request.getHeader(GLOBAL_USER_ID_HEADER), phone, tenantId));
        setTenantContext(tenantId);
    }

    private boolean tryBindUserContextFromJwt(HttpServletRequest request) {
        if (!allowDirectUserJwt || jwtService == null) {
            return false;
        }
        String authorizationHeader = request.getHeader(AUTHORIZATION_HEADER);
        if (!StringUtils.hasText(authorizationHeader) || !authorizationHeader.startsWith("Bearer ")) {
            return false;
        }
        Claims claims = jwtService.verify(authorizationHeader.substring(7).trim());
        String tenantId = claims.get("tenant_id", String.class);
        RequestUserContext.set(buildUserInfo(
                claims.getSubject(),
                claims.get("global_user_id", String.class),
                claims.get("phone", String.class),
                tenantId
        ));
        setTenantContext(tenantId);
        return true;
    }

    /** 仅在租户非空时绑定租户上下文，保持「无租户=旁路」语义。 */
    private void setTenantContext(String tenantId) {
        if (StringUtils.hasText(tenantId)) {
            TenantContext.set(tenantId);
        }
    }

    private RequestUserContext.UserInfo buildUserInfo(String userId, String globalUserId, String phone, String tenantId) {
        return new RequestUserContext.UserInfo(
                userId,
                StringUtils.hasText(globalUserId) ? globalUserId : userId,
                phone,
                tenantId
        );
    }
}

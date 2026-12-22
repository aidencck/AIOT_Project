package com.aiot.common.security;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GatewayHeaderAuthInterceptorBranchTest {

    private static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";
    private static final String USER_ID_HEADER = "X-User-Id";
    // 长度 ≥ InternalTokenUtils.MIN_TOKEN_LENGTH(24)，满足内部令牌最小长度阈值
    private static final String VALID_TOKEN = "internal-secret-token-0123456789";

    private final GatewayHeaderAuthInterceptor interceptor = new GatewayHeaderAuthInterceptor();

    @AfterEach
    void tearDown() {
        RequestUserContext.remove();
    }

    @Test
    void shouldRejectInternalRequestWhenConfiguredTokenIsMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/internal/home/check");
        request.addHeader(INTERNAL_TOKEN_HEADER, "provided");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));

        assertEquals(ResultCode.UNAUTHORIZED, ex.getResultCode());
    }

    @Test
    void shouldLeaveContextEmptyForInternalRequestWithoutUserHeader() {
        ReflectionTestUtils.setField(interceptor, "internalToken", VALID_TOKEN);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/internal/home/check");
        request.addHeader(INTERNAL_TOKEN_HEADER, VALID_TOKEN);

        boolean allowed = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertTrue(allowed);
        assertNull(RequestUserContext.get());
    }

    // Implements [AC-1]：配置令牌短于阈值 → fail-closed（即便请求令牌与配置值一致也拒绝）
    @Test
    void shouldRejectWhenConfiguredTokenShorterThanMinLength() {
        ReflectionTestUtils.setField(interceptor, "internalToken", "short-token");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/internal/home/check");
        request.addHeader(INTERNAL_TOKEN_HEADER, "short-token");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));

        assertEquals(ResultCode.UNAUTHORIZED, ex.getResultCode());
    }

    @Test
    void shouldFallbackGlobalUserIdToUserIdForNormalRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/home/users");
        request.addHeader(USER_ID_HEADER, "u-normal");

        boolean allowed = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertTrue(allowed);
        assertEquals("u-normal", RequestUserContext.get().getUserId());
        assertEquals("u-normal", RequestUserContext.get().getGlobalUserId());
    }

    @Test
    void shouldRejectNonBearerAuthorizationEvenWhenJwtFallbackEnabled() {
        ReflectionTestUtils.setField(interceptor, "allowDirectUserJwt", true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/device/list");
        request.addHeader("Authorization", "Basic abc");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));

        assertEquals(ResultCode.UNAUTHORIZED, ex.getResultCode());
    }
}

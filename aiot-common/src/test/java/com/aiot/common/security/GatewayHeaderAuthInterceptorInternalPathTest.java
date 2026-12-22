package com.aiot.common.security;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link GatewayHeaderAuthInterceptor#isInternalPath(String)} 默认判定与子类覆写行为测试。
 * Implements [AC-5]：默认只认 {@code /api/v1/internal/}；覆写后可扩展自定义内部前缀。
 */
class GatewayHeaderAuthInterceptorInternalPathTest {

    private static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";
    private static final String VALID_TOKEN = "internal-secret-token-0123456789";

    /** 覆写 isInternalPath：把 /api/v1/mqtt/ 一并纳入内部校验（模拟 mqtt-adapter）。 */
    private static final class MqttStyleInterceptor extends GatewayHeaderAuthInterceptor {
        @Override
        protected boolean isInternalPath(String uri) {
            return super.isInternalPath(uri) || (uri != null && uri.startsWith("/api/v1/mqtt/"));
        }
    }

    @AfterEach
    void tearDown() {
        RequestUserContext.remove();
    }

    @Test
    void defaultIsInternalPathOnlyMatchesInternalPrefix() {
        GatewayHeaderAuthInterceptor interceptor = new GatewayHeaderAuthInterceptor();

        assertTrue(interceptor.isInternalPath("/api/v1/internal/knowledge/registry"));
        assertFalse(interceptor.isInternalPath("/api/v1/mqtt/messages"));
        assertFalse(interceptor.isInternalPath("/api/v1/home/users"));
        assertFalse(interceptor.isInternalPath(null));
    }

    @Test
    void overriddenIsInternalPathExtendsInternalPrefix() {
        MqttStyleInterceptor interceptor = new MqttStyleInterceptor();

        assertTrue(interceptor.isInternalPath("/api/v1/mqtt/messages"));
        assertTrue(interceptor.isInternalPath("/api/v1/internal/parser/messages"));
        assertFalse(interceptor.isInternalPath("/api/v1/home/users"));
    }

    @Test
    void overrideForcesInternalTokenValidationOnCustomPrefix() {
        MqttStyleInterceptor interceptor = new MqttStyleInterceptor();
        ReflectionTestUtils.setField(interceptor, "internalToken", VALID_TOKEN);

        // 自定义内部前缀下缺 token → fail-closed（401）
        MockHttpServletRequest missingToken = new MockHttpServletRequest();
        missingToken.setRequestURI("/api/v1/mqtt/messages");
        BusinessException ex = assertThrows(BusinessException.class,
                () -> interceptor.preHandle(missingToken, new MockHttpServletResponse(), new Object()));
        assertEquals(ResultCode.UNAUTHORIZED, ex.getResultCode());

        // 携带正确 token → 放行
        MockHttpServletRequest valid = new MockHttpServletRequest();
        valid.setRequestURI("/api/v1/mqtt/messages");
        valid.addHeader(INTERNAL_TOKEN_HEADER, VALID_TOKEN);
        assertTrue(interceptor.preHandle(valid, new MockHttpServletResponse(), new Object()));
    }
}

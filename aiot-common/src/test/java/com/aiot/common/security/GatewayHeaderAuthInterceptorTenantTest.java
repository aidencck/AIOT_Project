package com.aiot.common.security;

import com.aiot.common.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GatewayHeaderAuthInterceptorTenantTest {

    private static final String USER_ID_HEADER = "X-User-Id";
    private static final String TENANT_ID_HEADER = "X-Tenant-Id";

    private final GatewayHeaderAuthInterceptor interceptor = new GatewayHeaderAuthInterceptor();

    @AfterEach
    void tearDown() {
        RequestUserContext.remove();
        TenantContext.clear();
    }

    @Test
    void shouldBindTenantContextFromHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/home/users");
        request.addHeader(USER_ID_HEADER, "u-1001");
        request.addHeader(TENANT_ID_HEADER, "home-001");

        boolean allowed = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertTrue(allowed);
        assertEquals("home-001", TenantContext.get());
        assertEquals("home-001", RequestUserContext.get().getTenantId());
    }

    @Test
    void shouldLeaveTenantContextEmptyWhenHeaderMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/home/users");
        request.addHeader(USER_ID_HEADER, "u-1002");

        boolean allowed = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertTrue(allowed);
        assertNull(TenantContext.get());
        assertNull(RequestUserContext.get().getTenantId());
    }

    @Test
    void shouldClearTenantContextAfterCompletion() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/home/users");
        request.addHeader(USER_ID_HEADER, "u-1003");
        request.addHeader(TENANT_ID_HEADER, "home-003");
        interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        interceptor.afterCompletion(request, new MockHttpServletResponse(), new Object(), null);

        assertNull(TenantContext.get());
        assertNull(RequestUserContext.get());
    }
}

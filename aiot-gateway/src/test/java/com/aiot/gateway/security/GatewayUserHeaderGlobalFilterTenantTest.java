package com.aiot.gateway.security;

import com.aiot.common.security.jwt.AiotJwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.impl.DefaultClaims;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class GatewayUserHeaderGlobalFilterTenantTest {

    private static final String TENANT_ID_HEADER = "X-Tenant-Id";

    @Test
    void shouldInjectTenantHeaderFromVerifiedToken() {
        AiotJwtService jwtService = Mockito.mock(AiotJwtService.class);
        Claims claims = new DefaultClaims();
        claims.setSubject("u-1001");
        claims.put("global_user_id", "g-1001");
        claims.put("phone", "13800000000");
        claims.put("tenant_id", "home-001");
        when(jwtService.verify("token-with-tenant")).thenReturn(claims);

        GatewayUserHeaderGlobalFilter filter = new GatewayUserHeaderGlobalFilter(jwtService);
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/homes")
                        .header("Authorization", "Bearer token-with-tenant")
                        .build()
        );

        AtomicReference<String> tenantId = new AtomicReference<>();
        AtomicBoolean chainCalled = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            chainCalled.set(true);
            tenantId.set(ex.getRequest().getHeaders().getFirst(TENANT_ID_HEADER));
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertTrue(chainCalled.get());
        assertEquals("home-001", tenantId.get());
    }

    @Test
    void shouldStripSpoofedTenantHeaderWithoutToken() {
        GatewayUserHeaderGlobalFilter filter =
                new GatewayUserHeaderGlobalFilter(Mockito.mock(AiotJwtService.class));
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/homes")
                        .header(TENANT_ID_HEADER, "spoofed-tenant")
                        .build()
        );

        AtomicReference<String> tenantId = new AtomicReference<>("unset");
        AtomicBoolean chainCalled = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            chainCalled.set(true);
            tenantId.set(ex.getRequest().getHeaders().getFirst(TENANT_ID_HEADER));
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertTrue(chainCalled.get());
        assertNull(tenantId.get());
    }

    @Test
    void shouldNotInjectTenantHeaderWhenNoToken() {
        GatewayUserHeaderGlobalFilter filter =
                new GatewayUserHeaderGlobalFilter(Mockito.mock(AiotJwtService.class));
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/homes").build()
        );

        AtomicReference<String> tenantId = new AtomicReference<>("unset");
        GatewayFilterChain chain = ex -> {
            tenantId.set(ex.getRequest().getHeaders().getFirst(TENANT_ID_HEADER));
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertNull(tenantId.get());
    }
}

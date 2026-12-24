package com.aiot.device.security;

import com.aiot.common.api.ResultCode;
import com.aiot.common.dto.home.HomeRoomRelationCheckResp;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.http.CrossServiceHttpExecutor;
import com.aiot.common.http.CrossServiceHttpProperties;
import com.aiot.common.tenant.TenantContext;
import com.aiot.device.utils.UserContext;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HomePermissionServiceTest {

    private HttpServer server;
    private final AtomicReference<String> capturedPath = new AtomicReference<>();
    private final AtomicReference<String> capturedToken = new AtomicReference<>();
    private final AtomicReference<String> capturedUserId = new AtomicReference<>();
    private final AtomicReference<String> capturedGlobalUserId = new AtomicReference<>();
    private final AtomicReference<String> capturedTenantId = new AtomicReference<>();
    private HomePermissionService homePermissionService;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/api/v1/internal/homes/home-1/permission/check", exchange -> {
            capturedPath.set(exchange.getRequestURI().toString());
            capturedToken.set(exchange.getRequestHeaders().getFirst("X-Internal-Token"));
            capturedUserId.set(exchange.getRequestHeaders().getFirst("X-User-Id"));
            capturedGlobalUserId.set(exchange.getRequestHeaders().getFirst("X-Global-User-Id"));
            capturedTenantId.set(exchange.getRequestHeaders().getFirst("X-Tenant-Id"));
            byte[] body = "{\"code\":200,\"message\":\"操作成功\",\"data\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.createContext("/api/v1/internal/homes/home-1/relation/check", exchange -> {
            capturedPath.set(exchange.getRequestURI().toString());
            capturedToken.set(exchange.getRequestHeaders().getFirst("X-Internal-Token"));
            capturedTenantId.set(exchange.getRequestHeaders().getFirst("X-Tenant-Id"));
            byte[] body = "{\"code\":200,\"message\":\"操作成功\",\"data\":{\"homeExists\":true,\"roomExists\":true,\"roomBelongsToHome\":true}}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        // 默认执行器为单线程串行处理；显式线程池避免与客户端 keep-alive 交互时的排队等待。
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();

        CrossServiceHttpProperties properties = new CrossServiceHttpProperties();
        // CI 抗抖动：真实 HttpServer + Reactor Netty 在冷 JVM/受争抢 runner 上首连可达秒级，
        // 原 1500ms 会间歇性 TimeoutException（main CI 实测 flaky）。
        // 放宽到 15s，仅影响本用例等待上限，不放宽任何生产/门禁阈值。
        properties.setTimeoutMs(15000L);
        properties.setMaxRetries(0);
        properties.setRetryBackoffMs(1L);
        properties.setCircuitBreakerFailureThreshold(3);
        properties.setCircuitBreakerOpenMs(1000L);
        properties.validate();

        homePermissionService = new HomePermissionService(new CrossServiceHttpExecutor(properties), WebClient.builder());
        ReflectionTestUtils.setField(homePermissionService, "homeServiceBaseUrl",
                "http://127.0.0.1:" + server.getAddress().getPort());
        ReflectionTestUtils.setField(homePermissionService, "internalToken", "inner-token-2026");

        UserContext.set(new UserContext.UserInfo("u-1", "gu-1", "13800000000"));
        TenantContext.set("home-001");
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
        UserContext.remove();
        TenantContext.clear();
    }

    @Test
    void requireHomePermission_shouldCallInternalEndpointWithTrustedHeaders() {
        homePermissionService.requireHomePermission("home-1", 3, "deny");

        assertEquals("/api/v1/internal/homes/home-1/permission/check?minRole=3", capturedPath.get());
        assertEquals("inner-token-2026", capturedToken.get());
        assertEquals("u-1", capturedUserId.get());
        assertEquals("gu-1", capturedGlobalUserId.get());
        assertEquals("home-001", capturedTenantId.get());
    }

    @Test
    void requireHomePermission_shouldRejectWhenInternalTokenMissing() {
        ReflectionTestUtils.setField(homePermissionService, "internalToken", "");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> homePermissionService.requireHomePermission("home-1", 3, "deny"));
        assertEquals(ResultCode.UNAUTHORIZED, ex.getResultCode());
    }

    @Test
    void checkHomeRoomRelation_shouldCallInternalEndpoint() {
        HomeRoomRelationCheckResp resp = homePermissionService.checkHomeRoomRelation("home-1", "room-1");

        assertEquals("/api/v1/internal/homes/home-1/relation/check?roomId=room-1", capturedPath.get());
        assertEquals("inner-token-2026", capturedToken.get());
        assertEquals("home-001", capturedTenantId.get());
        assertEquals(Boolean.TRUE, resp.getHomeExists());
        assertEquals(Boolean.TRUE, resp.getRoomExists());
        assertEquals(Boolean.TRUE, resp.getRoomBelongsToHome());
    }
}

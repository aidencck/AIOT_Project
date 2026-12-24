package com.aiot.auth.controller;

import com.aiot.auth.dto.EmqxWebhookReq;
import com.aiot.auth.service.AuthMetrics;
import com.aiot.auth.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link EmqxAuthController#webhook} 单元测试：覆盖校验通过（200 success）与校验失败（401 invalid signature）两条分支。
 * 与既有 MockMvc 契约测试互补，聚焦控制器分支而非 HTTP 编解码。
 */
class EmqxAuthControllerWebhookTest {

    private AuthService authService;
    private AuthMetrics authMetrics;
    private EmqxAuthController controller;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        authMetrics = mock(AuthMetrics.class);
        controller = new EmqxAuthController(authService, authMetrics);
    }

    @Test
    void webhook_whenVerified_shouldReturnSuccessAndHandleStatus() {
        EmqxWebhookReq req = req("client.connected", "c1", "u1", 1_786_000_000L);
        when(authService.verifyWebhook("client.connected", "c1", "u1", 1_786_000_000L, "sig", "tok"))
                .thenReturn(true);

        ResponseEntity<String> response = controller.webhook(req, "sig", "tok");

        assertEquals(200, response.getStatusCode().value());
        assertEquals("success", response.getBody());
        verify(authMetrics).recordWebhookRequest();
        verify(authService).handleDeviceStatusWebhook(req);
    }

    @Test
    void webhook_whenNotVerified_shouldReturnUnauthorizedAndSkipStatus() {
        EmqxWebhookReq req = req("client.connected", "c1", "u1", 1_786_000_000L);
        when(authService.verifyWebhook("client.connected", "c1", "u1", 1_786_000_000L, null, null))
                .thenReturn(false);

        ResponseEntity<String> response = controller.webhook(req, null, null);

        assertEquals(401, response.getStatusCode().value());
        assertEquals("invalid signature", response.getBody());
        verify(authMetrics).recordWebhookRequest();
        verify(authService, never()).handleDeviceStatusWebhook(any());
    }

    private EmqxWebhookReq req(String action, String clientid, String username, Long timestamp) {
        EmqxWebhookReq req = new EmqxWebhookReq();
        req.setAction(action);
        req.setClientid(clientid);
        req.setUsername(username);
        req.setTimestamp(timestamp);
        return req;
    }
}

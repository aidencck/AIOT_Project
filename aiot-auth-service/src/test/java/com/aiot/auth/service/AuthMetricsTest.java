package com.aiot.auth.service;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link AuthMetrics} 埋点回归：验证四个计数器在预注册/递增/标签维度上的确定性行为。
 */
class AuthMetricsTest {

    private MeterRegistry registry;
    private AuthMetrics authMetrics;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        authMetrics = new AuthMetrics(registry);
    }

    @Test
    void constructor_shouldPreRegisterWebhookRequestCounterAtZero() {
        assertEquals(0.0, registry.get("aiot.auth.webhook.request.total")
                .tag("source", "emqx").counter().count());
    }

    @Test
    void recordWebhookRequest_shouldIncrementCounter() {
        authMetrics.recordWebhookRequest();
        authMetrics.recordWebhookRequest();

        assertEquals(2.0, registry.get("aiot.auth.webhook.request.total")
                .tag("source", "emqx").counter().count());
    }

    @Test
    void recordAuthAttempt_shouldIncrementCounter() {
        authMetrics.recordAuthAttempt();

        assertEquals(1.0, registry.get("aiot.auth.emqx.attempt.total")
                .tag("source", "emqx").counter().count());
    }

    @Test
    void recordAuthDeny_shouldIncrementCounterWithReasonTag() {
        authMetrics.recordAuthDeny("credential_not_found");

        assertEquals(1.0, registry.get("aiot.auth.emqx.deny.total")
                .tag("source", "emqx").tag("reason", "credential_not_found").counter().count());
    }

    @Test
    void recordWebhookReject_shouldIncrementCounterWithReasonTag() {
        authMetrics.recordWebhookReject("signature_invalid");

        assertEquals(1.0, registry.get("aiot.auth.webhook.reject.total")
                .tag("source", "emqx").tag("reason", "signature_invalid").counter().count());
    }
}

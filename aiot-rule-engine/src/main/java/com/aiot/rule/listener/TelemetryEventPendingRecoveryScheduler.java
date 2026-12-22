package com.aiot.rule.listener;

import com.aiot.common.config.RedisStreamPendingRecoveryScheduler;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class TelemetryEventPendingRecoveryScheduler {

    private final boolean enabled;
    private final RedisStreamPendingRecoveryScheduler delegate;

    public TelemetryEventPendingRecoveryScheduler(
            StringRedisTemplate stringRedisTemplate,
            TelemetryEventSubscriber subscriber,
            MeterRegistry meterRegistry,
            @Value("${aiot.events.telemetry-stream:aiot:stream:telemetry}") String streamKey,
            @Value("${aiot.events.telemetry-stream-group:aiot-rule-engine-telemetry-group}") String group,
            @Value("${aiot.events.telemetry-stream-consumer:aiot-rule-engine-telemetry}") String consumer,
            @Value("${aiot.events.pending-reclaim.enabled:true}") boolean enabled,
            @Value("${aiot.events.pending-reclaim.max-batch-size:64}") int maxBatchSize,
            @Value("${aiot.events.pending-reclaim.min-idle-ms:60000}") long minIdleMs,
            @Value("${aiot.events.pending-reclaim.max-delivery-count:10}") int maxDeliveryCount) {
        this.enabled = enabled;
        this.delegate = new RedisStreamPendingRecoveryScheduler(
                stringRedisTemplate, subscriber::onMessage, meterRegistry, "aiot-rule-engine",
                streamKey, group, consumer, maxBatchSize, minIdleMs, maxDeliveryCount);
    }

    @Scheduled(fixedDelayString = "${aiot.events.pending-reclaim.fixed-delay-ms:30000}")
    public void recoverPending() {
        if (!enabled) {
            return;
        }
        delegate.recoverPending();
    }
}

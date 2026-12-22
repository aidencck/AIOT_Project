package com.aiot.mqtt.listener;

import com.aiot.common.config.RedisStreamPendingRecoveryScheduler;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Implements [T1] 指令下行 pending 回收：定时重放 PEL 中未 ACK 的消息，避免消费中断导致下行丢失。
 */
@Component
@ConditionalOnProperty(name = "aiot.mqtt.downlink.enabled", havingValue = "true")
public class CommandDispatchPendingRecoveryScheduler {

    private final boolean enabled;
    private final RedisStreamPendingRecoveryScheduler delegate;

    public CommandDispatchPendingRecoveryScheduler(
            StringRedisTemplate stringRedisTemplate,
            CommandDispatchSubscriber commandDispatchSubscriber,
            MeterRegistry meterRegistry,
            @Value("${aiot.events.device-status-stream:aiot:stream:device-event}") String streamKey,
            @Value("${aiot.events.command-dispatch-stream-group:aiot-mqtt-adapter-group}") String group,
            @Value("${aiot.events.command-dispatch-stream-consumer:aiot-mqtt-adapter}") String consumer,
            @Value("${aiot.events.pending-reclaim.enabled:true}") boolean enabled,
            @Value("${aiot.events.pending-reclaim.max-batch-size:64}") int maxBatchSize,
            @Value("${aiot.events.pending-reclaim.min-idle-ms:60000}") long minIdleMs,
            @Value("${aiot.events.pending-reclaim.max-delivery-count:10}") int maxDeliveryCount) {
        this.enabled = enabled;
        this.delegate = new RedisStreamPendingRecoveryScheduler(
                stringRedisTemplate, commandDispatchSubscriber::onMessage, meterRegistry, "aiot-mqtt-adapter",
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

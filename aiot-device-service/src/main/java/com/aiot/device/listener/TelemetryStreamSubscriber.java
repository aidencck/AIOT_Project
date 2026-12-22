package com.aiot.device.listener;

import com.aiot.common.event.DeviceEvent;
import com.aiot.device.service.DeviceTelemetryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamListener;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Implements [D5/W2.3] 遥测事件流消费者：消费 aiot:stream:telemetry，幂等落库 device_telemetry。
 *
 * <p>ACK/DLQ/重试模型与设备状态流一致：处理成功 ACK；异常发布到 DLQ 后 ACK；
 * DLQ 发布失败则保持 pending 等待 PEL 回收重试。</p>
 */
@Slf4j
@Component
public class TelemetryStreamSubscriber implements StreamListener<String, MapRecord<String, String, String>> {

    private static final String SERVICE_TAG = "aiot-device-service";

    private final ObjectMapper objectMapper;
    private final DeviceTelemetryService deviceTelemetryService;
    private final StringRedisTemplate stringRedisTemplate;
    private final String telemetryStream;
    private final String dlqStream;
    private final String group;
    private final int maxAttempts;
    private final long retryBackoffMs;
    private final Counter consumedCounter;
    private final Counter successCounter;
    private final Counter failedCounter;
    private final Counter retriedCounter;
    private final Counter dlqPublishedCounter;
    private final Counter dlqPublishFailedCounter;
    private final Counter ackSuccessCounter;
    private final Counter ackFailedCounter;
    private final Timer consumeLatencyTimer;

    public TelemetryStreamSubscriber(
            ObjectMapper objectMapper,
            DeviceTelemetryService deviceTelemetryService,
            StringRedisTemplate stringRedisTemplate,
            MeterRegistry meterRegistry,
            @Value("${aiot.events.telemetry-stream:aiot:stream:telemetry}") String telemetryStream,
            @Value("${aiot.events.telemetry-dlq-stream:aiot:stream:telemetry:dlq}") String dlqStream,
            @Value("${aiot.events.consume-retry.max-attempts:3}") int maxAttempts,
            @Value("${aiot.events.consume-retry.backoff-ms:200}") long retryBackoffMs,
            @Value("${aiot.events.telemetry-stream-group:aiot-device-service-telemetry-group}") String group) {
        this.objectMapper = objectMapper;
        this.deviceTelemetryService = deviceTelemetryService;
        this.stringRedisTemplate = stringRedisTemplate;
        this.telemetryStream = Objects.requireNonNull(telemetryStream, "telemetryStream");
        this.dlqStream = Objects.requireNonNull(dlqStream, "dlqStream");
        this.group = Objects.requireNonNull(group, "group");
        this.maxAttempts = Math.max(maxAttempts, 1);
        this.retryBackoffMs = Math.max(retryBackoffMs, 0L);
        this.consumedCounter = Counter.builder("aiot.stream.consume.total")
                .tag("service", SERVICE_TAG).tag("stream", telemetryStream).register(meterRegistry);
        this.successCounter = Counter.builder("aiot.stream.consume.success.total")
                .tag("service", SERVICE_TAG).tag("stream", telemetryStream).register(meterRegistry);
        this.failedCounter = Counter.builder("aiot.stream.consume.failed.total")
                .tag("service", SERVICE_TAG).tag("stream", telemetryStream).register(meterRegistry);
        this.retriedCounter = Counter.builder("aiot.stream.consume.retried.total")
                .tag("service", SERVICE_TAG).tag("stream", telemetryStream).register(meterRegistry);
        this.dlqPublishedCounter = Counter.builder("aiot.stream.dlq.published.total")
                .tag("service", SERVICE_TAG).tag("stream", telemetryStream).register(meterRegistry);
        this.dlqPublishFailedCounter = Counter.builder("aiot.stream.dlq.publish.failed.total")
                .tag("service", SERVICE_TAG).tag("stream", telemetryStream).register(meterRegistry);
        this.ackSuccessCounter = Counter.builder("aiot.stream.ack.success.total")
                .tag("service", SERVICE_TAG).tag("stream", telemetryStream).register(meterRegistry);
        this.ackFailedCounter = Counter.builder("aiot.stream.ack.failed.total")
                .tag("service", SERVICE_TAG).tag("stream", telemetryStream).register(meterRegistry);
        this.consumeLatencyTimer = Timer.builder("aiot.stream.consume.latency")
                .tag("service", SERVICE_TAG).tag("stream", telemetryStream).register(meterRegistry);
    }

    @Override
    public void onMessage(MapRecord<String, String, String> message) {
        long startNanos = System.nanoTime();
        consumedCounter.increment();
        String body = message.getValue().get("payload");
        boolean shouldAck = false;
        try {
            if (body == null) {
                log.warn("Skip telemetry stream message without payload, stream={}, recordId={}",
                        message.getStream(), message.getId());
                shouldAck = true;
                successCounter.increment();
                return;
            }
            DeviceEvent event = processWithRetry(body, message);
            // Implements [D5/W2.3]：遥测物模型属性上报幂等落库（重复由 event_id 去重静默跳过）
            deviceTelemetryService.persist(event);
            shouldAck = true;
            successCounter.increment();
        } catch (Exception ex) {
            failedCounter.increment();
            shouldAck = publishToDlq(message, body, ex);
            log.warn("Failed to consume telemetry stream event, stream={}, recordId={}",
                    message.getStream(), message.getId(), ex);
            if (!shouldAck) {
                throw new RuntimeException("DLQ publish failed, keep message pending for retry", ex);
            }
        } finally {
            if (shouldAck) {
                acknowledge(message);
            }
            consumeLatencyTimer.record(Duration.ofNanos(System.nanoTime() - startNanos));
        }
    }

    private DeviceEvent processWithRetry(String body, MapRecord<String, String, String> message) throws Exception {
        int attempt = 1;
        while (true) {
            try {
                return objectMapper.readValue(body, DeviceEvent.class);
            } catch (Exception ex) {
                if (attempt >= maxAttempts) {
                    throw ex;
                }
                attempt++;
                retriedCounter.increment();
                log.warn("Retry consume telemetry event, stream={}, recordId={}, nextAttempt={}",
                        message.getStream(), message.getId(), attempt, ex);
                sleepQuietly(retryBackoffMs);
            }
        }
    }

    private void sleepQuietly(long sleepMs) {
        if (sleepMs <= 0L) {
            return;
        }
        try {
            Thread.sleep(sleepMs);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private void acknowledge(MapRecord<String, String, String> message) {
        try {
            stringRedisTemplate.opsForStream().acknowledge(
                    Objects.requireNonNull(telemetryStream, "telemetryStream"),
                    Objects.requireNonNull(group, "group"),
                    Objects.requireNonNull(message.getId(), "recordId"));
            ackSuccessCounter.increment();
        } catch (Exception ex) {
            ackFailedCounter.increment();
            log.warn("Failed to ACK telemetry stream message, stream={}, group={}, recordId={}",
                    telemetryStream, group, message.getId(), ex);
        }
    }

    private boolean publishToDlq(MapRecord<String, String, String> message, String body, Exception error) {
        try {
            Map<String, String> dlqPayload = new LinkedHashMap<>();
            dlqPayload.put("sourceStream", telemetryStream);
            dlqPayload.put("recordId", String.valueOf(message.getId()));
            dlqPayload.put("consumerGroup", group);
            dlqPayload.put("failedAt", Instant.now().toString());
            dlqPayload.put("error", error.getClass().getSimpleName() + ":" + error.getMessage());
            dlqPayload.put("payload", body == null ? "" : body);
            stringRedisTemplate.opsForStream().add(
                    StreamRecords.mapBacked(dlqPayload)
                            .withStreamKey(Objects.requireNonNull(dlqStream, "dlqStream")));
            dlqPublishedCounter.increment();
            return true;
        } catch (Exception ex) {
            dlqPublishFailedCounter.increment();
            log.error("Failed to publish telemetry stream message to DLQ, dlqStream={}, recordId={}",
                    dlqStream, message.getId(), ex);
            return false;
        }
    }
}

package com.aiot.mqtt.listener;

import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.mqtt.client.DeviceCommandDispatchClient;
import com.aiot.mqtt.dto.CommandDispatchMessage;
import com.aiot.mqtt.service.DownlinkPublisher;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Implements [T1] 指令下行 Redis Stream 消费者。
 *
 * <p>消费 {@code aiot:stream:device-event}，仅处理 {@link DeviceEventType#COMMAND_DISPATCH}
 * （忽略其他事件类型）：解析 payload → {@link DownlinkPublisher} 下行到 EMQX → 回填 message_id。
 * 失败按「重试 N 次 → DLQ」处理；带 consumer group + ACK + pending 回收 + Micrometer 指标。</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "aiot.mqtt.downlink.enabled", havingValue = "true")
public class CommandDispatchSubscriber implements StreamListener<String, MapRecord<String, String, String>> {

    private final ObjectMapper objectMapper;
    private final StringRedisTemplate stringRedisTemplate;
    private final DownlinkPublisher downlinkPublisher;
    private final DeviceCommandDispatchClient deviceCommandDispatchClient;
    private final String stream;
    private final String dlqStream;
    private final String group;
    private final int maxAttempts;
    private final long retryBackoffMs;

    private final Counter consumedCounter;
    private final Counter successCounter;
    private final Counter ignoredCounter;
    private final Counter failedCounter;
    private final Counter retriedCounter;
    private final Counter dlqPublishedCounter;
    private final Counter dlqPublishFailedCounter;
    private final Counter ackSuccessCounter;
    private final Counter ackFailedCounter;
    private final Timer consumeLatencyTimer;

    public CommandDispatchSubscriber(
            ObjectMapper objectMapper,
            StringRedisTemplate stringRedisTemplate,
            DownlinkPublisher downlinkPublisher,
            DeviceCommandDispatchClient deviceCommandDispatchClient,
            MeterRegistry meterRegistry,
            @Value("${aiot.events.device-status-stream:aiot:stream:device-event}") String stream,
            @Value("${aiot.events.command-dispatch-dlq-stream:aiot:stream:device-event:dlq}") String dlqStream,
            @Value("${aiot.events.command-dispatch-stream-group:aiot-mqtt-adapter-group}") String group,
            @Value("${aiot.events.consume-retry.max-attempts:3}") int maxAttempts,
            @Value("${aiot.events.consume-retry.backoff-ms:200}") long retryBackoffMs) {
        this.objectMapper = objectMapper;
        this.stringRedisTemplate = stringRedisTemplate;
        this.downlinkPublisher = downlinkPublisher;
        this.deviceCommandDispatchClient = deviceCommandDispatchClient;
        this.stream = Objects.requireNonNull(stream, "stream");
        this.dlqStream = Objects.requireNonNull(dlqStream, "dlqStream");
        this.group = Objects.requireNonNull(group, "group");
        this.maxAttempts = Math.max(maxAttempts, 1);
        this.retryBackoffMs = Math.max(retryBackoffMs, 0L);
        this.consumedCounter = counter(meterRegistry, "aiot.stream.consume.total", stream);
        this.successCounter = counter(meterRegistry, "aiot.stream.consume.success.total", stream);
        this.ignoredCounter = counter(meterRegistry, "aiot.mqtt.command.ignored.total", stream);
        this.failedCounter = counter(meterRegistry, "aiot.stream.consume.failed.total", stream);
        this.retriedCounter = counter(meterRegistry, "aiot.stream.consume.retried.total", stream);
        this.dlqPublishedCounter = counter(meterRegistry, "aiot.stream.dlq.published.total", dlqStream);
        this.dlqPublishFailedCounter = counter(meterRegistry, "aiot.stream.dlq.publish.failed.total", dlqStream);
        this.ackSuccessCounter = counter(meterRegistry, "aiot.stream.ack.success.total", stream);
        this.ackFailedCounter = counter(meterRegistry, "aiot.stream.ack.failed.total", stream);
        this.consumeLatencyTimer = Timer.builder("aiot.stream.consume.latency")
                .tag("service", "aiot-mqtt-adapter")
                .tag("stream", stream)
                .register(meterRegistry);
    }

    private Counter counter(MeterRegistry meterRegistry, String name, String streamTag) {
        return Counter.builder(name)
                .tag("service", "aiot-mqtt-adapter")
                .tag("stream", streamTag)
                .register(meterRegistry);
    }

    @Override
    public void onMessage(MapRecord<String, String, String> message) {
        long startNanos = System.nanoTime();
        consumedCounter.increment();
        String body = message.getValue().get("payload");
        boolean shouldAck = false;
        try {
            if (body == null) {
                log.warn("Skip stream message without payload, stream={}, recordId={}", message.getStream(), message.getId());
                successCounter.increment();
                shouldAck = true;
                return;
            }
            DeviceEvent event = objectMapper.readValue(body, DeviceEvent.class);
            if (event.getEventType() != DeviceEventType.COMMAND_DISPATCH) {
                // Implements [T1]：仅处理 COMMAND_DISPATCH，其他事件类型直接 ACK 忽略
                ignoredCounter.increment();
                successCounter.increment();
                shouldAck = true;
                return;
            }
            dispatchWithRetry(event, message);
            successCounter.increment();
            shouldAck = true;
        } catch (Exception ex) {
            failedCounter.increment();
            shouldAck = publishToDlq(message, body, ex);
            log.warn("Failed to consume COMMAND_DISPATCH event, stream={}, recordId={}, rawBody={}",
                    message.getStream(), message.getId(), body, ex);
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

    private void dispatchWithRetry(DeviceEvent event, MapRecord<String, String, String> message) throws Exception {
        CommandDispatchMessage command = buildMessage(event);
        int attempt = 1;
        while (true) {
            try {
                String messageId = downlinkPublisher.publishCommand(command);
                deviceCommandDispatchClient.markDispatched(command.getCommandId(), messageId);
                return;
            } catch (Exception ex) {
                if (attempt >= maxAttempts) {
                    throw ex;
                }
                attempt++;
                retriedCounter.increment();
                log.warn("Retry COMMAND_DISPATCH downlink, stream={}, recordId={}, commandId={}, nextAttempt={}",
                        message.getStream(), message.getId(), command.getCommandId(), attempt, ex);
                sleepQuietly(retryBackoffMs);
            }
        }
    }

    private CommandDispatchMessage buildMessage(DeviceEvent event) {
        Map<String, Object> payload = toMap(event.getPayload());
        return CommandDispatchMessage.builder()
                .commandId(asText(payload.get("commandId")))
                .deviceId(firstNonBlank(asText(payload.get("deviceId")), event.getDeviceId()))
                .productKey(asText(payload.get("productKey")))
                .deviceName(asText(payload.get("deviceName")))
                .commandName(asText(payload.get("commandName")))
                .params(toMap(payload.get("params")))
                .status(firstNonBlank(asText(payload.get("status")), "SENT"))
                .traceId(firstNonBlank(event.getTraceId(), asText(payload.get("traceId"))))
                .messageId(UUID.randomUUID().toString().replace("-", ""))
                .createdAt(System.currentTimeMillis())
                .build();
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

    private boolean acknowledge(MapRecord<String, String, String> message) {
        try {
            stringRedisTemplate.opsForStream().acknowledge(stream, group, message.getId());
            ackSuccessCounter.increment();
            return true;
        } catch (Exception ex) {
            ackFailedCounter.increment();
            log.warn("Failed to ACK stream message, stream={}, group={}, recordId={}",
                    stream, group, message.getId(), ex);
            return false;
        }
    }

    private boolean publishToDlq(MapRecord<String, String, String> message, String body, Exception error) {
        try {
            Map<String, String> dlqPayload = new LinkedHashMap<>();
            dlqPayload.put("sourceStream", stream);
            dlqPayload.put("recordId", String.valueOf(message.getId()));
            dlqPayload.put("consumerGroup", group);
            dlqPayload.put("failedAt", Instant.now().toString());
            dlqPayload.put("error", error.getClass().getSimpleName() + ":" + error.getMessage());
            dlqPayload.put("maxAttempts", String.valueOf(maxAttempts));
            dlqPayload.put("payload", body == null ? "" : body);
            stringRedisTemplate.opsForStream().add(
                    StreamRecords.mapBacked(dlqPayload).withStreamKey(dlqStream));
            dlqPublishedCounter.increment();
            return true;
        } catch (Exception ex) {
            dlqPublishFailedCounter.increment();
            log.error("Failed to publish stream message to DLQ, dlqStream={}, recordId={}",
                    dlqStream, message.getId(), ex);
            return false;
        }
    }

    private Map<String, Object> toMap(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new HashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            return result;
        }
        return new HashMap<>();
    }

    private String asText(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private String firstNonBlank(String first, String second) {
        return StringUtils.hasText(first) ? first : second;
    }
}

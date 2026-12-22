package com.aiot.rule.listener;

import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.rule.service.RuleLifecycleService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TelemetryEventSubscriberTest {

    private StringRedisTemplate stringRedisTemplate;
    private StreamOperations<String, Object, Object> streamOperations;
    private RuleLifecycleService ruleLifecycleService;
    private TelemetryEventSubscriber subscriber;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        stringRedisTemplate = mock(StringRedisTemplate.class);
        streamOperations = mock(StreamOperations.class);
        ruleLifecycleService = mock(RuleLifecycleService.class);
        when(stringRedisTemplate.opsForStream()).thenReturn(streamOperations);
        subscriber = new TelemetryEventSubscriber(
                objectMapper,
                ruleLifecycleService,
                stringRedisTemplate,
                new SimpleMeterRegistry(),
                "aiot:stream:telemetry",
                "aiot:stream:telemetry:dlq",
                2,
                0,
                "aiot-rule-engine-telemetry-group"
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void onMessage_shouldExecuteRuleAndAckOnSuccess() throws Exception {
        MapRecord<String, String, String> record = mock(MapRecord.class);
        when(record.getId()).thenReturn(RecordId.of("1-0"));
        when(record.getStream()).thenReturn("aiot:stream:telemetry");
        DeviceEvent event = DeviceEvent.builder()
                .eventId("evt-1")
                .eventType(DeviceEventType.TELEMETRY_PROPERTY_REPORT)
                .deviceId("d-1")
                .timestamp(System.currentTimeMillis())
                .traceId("trace-1")
                .build();
        when(record.getValue()).thenReturn(Map.of("payload", objectMapper.writeValueAsString(event)));

        subscriber.onMessage(record);

        verify(ruleLifecycleService, times(1)).executeByEvent(any(DeviceEvent.class));
        verify(streamOperations).acknowledge("aiot:stream:telemetry", "aiot-rule-engine-telemetry-group", RecordId.of("1-0"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void onMessage_shouldPublishDlqAndAckWhenHandlerStillFails() throws Exception {
        MapRecord<String, String, String> record = mock(MapRecord.class);
        when(record.getId()).thenReturn(RecordId.of("2-0"));
        when(record.getStream()).thenReturn("aiot:stream:telemetry");
        DeviceEvent event = DeviceEvent.builder()
                .eventId("evt-2")
                .eventType(DeviceEventType.TELEMETRY_PROPERTY_REPORT)
                .deviceId("d-2")
                .timestamp(System.currentTimeMillis())
                .build();
        when(record.getValue()).thenReturn(Map.of("payload", objectMapper.writeValueAsString(event)));
        when(streamOperations.add(any(MapRecord.class))).thenReturn(RecordId.of("99-0"));
        org.mockito.Mockito.doThrow(new RuntimeException("rule failed"))
                .when(ruleLifecycleService).executeByEvent(any(DeviceEvent.class));

        subscriber.onMessage(record);

        verify(ruleLifecycleService, times(2)).executeByEvent(any(DeviceEvent.class));
        verify(streamOperations, times(1)).add(any(MapRecord.class));
        verify(streamOperations).acknowledge("aiot:stream:telemetry", "aiot-rule-engine-telemetry-group", RecordId.of("2-0"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void onMessage_shouldAckAndSkipWhenPayloadMissing() {
        MapRecord<String, String, String> record = mock(MapRecord.class);
        when(record.getId()).thenReturn(RecordId.of("3-0"));
        when(record.getStream()).thenReturn("aiot:stream:telemetry");
        when(record.getValue()).thenReturn(Map.of());

        subscriber.onMessage(record);

        verify(ruleLifecycleService, never()).executeByEvent(any(DeviceEvent.class));
        verify(streamOperations).acknowledge("aiot:stream:telemetry", "aiot-rule-engine-telemetry-group", RecordId.of("3-0"));
    }
}

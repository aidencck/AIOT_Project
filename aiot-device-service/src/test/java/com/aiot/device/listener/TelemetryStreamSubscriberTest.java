package com.aiot.device.listener;

import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.device.service.DeviceTelemetryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TelemetryStreamSubscriberTest {

    private StringRedisTemplate stringRedisTemplate;
    private StreamOperations<String, Object, Object> streamOperations;
    private DeviceTelemetryService deviceTelemetryService;
    private TelemetryStreamSubscriber subscriber;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        stringRedisTemplate = mock(StringRedisTemplate.class);
        streamOperations = mock(StreamOperations.class);
        deviceTelemetryService = mock(DeviceTelemetryService.class);
        when(stringRedisTemplate.opsForStream()).thenReturn(streamOperations);
        subscriber = new TelemetryStreamSubscriber(
                objectMapper,
                deviceTelemetryService,
                stringRedisTemplate,
                new SimpleMeterRegistry(),
                "aiot:stream:telemetry",
                "aiot:stream:telemetry:dlq",
                3,
                0L,
                "aiot-device-service-telemetry-group");
    }

    @Test
    @SuppressWarnings("unchecked")
    void onMessage_shouldPersistAndAck() throws Exception {
        MapRecord<String, String, String> record = mock(MapRecord.class);
        when(record.getId()).thenReturn(RecordId.of("1-0"));
        when(record.getStream()).thenReturn("aiot:stream:telemetry");
        DeviceEvent event = DeviceEvent.builder()
                .eventId("evt-1")
                .eventType(DeviceEventType.TELEMETRY_PROPERTY_REPORT)
                .deviceId("gdev-1")
                .timestamp(System.currentTimeMillis())
                .payload(Map.of("productKey", "pk-1", "properties", Map.of("temp", 26.5)))
                .build();
        when(record.getValue()).thenReturn(Map.of("payload", objectMapper.writeValueAsString(event)));
        when(deviceTelemetryService.persist(any(DeviceEvent.class))).thenReturn(true);

        subscriber.onMessage(record);

        verify(deviceTelemetryService).persist(any(DeviceEvent.class));
        verify(streamOperations).acknowledge("aiot:stream:telemetry",
                "aiot-device-service-telemetry-group", RecordId.of("1-0"));
        verify(streamOperations, never()).add(any(MapRecord.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void onMessage_shouldPublishDlqAndAckWhenPersistFails() throws Exception {
        MapRecord<String, String, String> record = mock(MapRecord.class);
        when(record.getId()).thenReturn(RecordId.of("2-0"));
        when(record.getStream()).thenReturn("aiot:stream:telemetry");
        DeviceEvent event = DeviceEvent.builder()
                .eventId("evt-2")
                .eventType(DeviceEventType.TELEMETRY_PROPERTY_REPORT)
                .deviceId("gdev-2")
                .payload(Map.of("properties", Map.of("temp", 1)))
                .build();
        when(record.getValue()).thenReturn(Map.of("payload", objectMapper.writeValueAsString(event)));
        when(deviceTelemetryService.persist(any(DeviceEvent.class))).thenThrow(new RuntimeException("db down"));
        when(streamOperations.add(any(MapRecord.class))).thenReturn(RecordId.of("99-0"));

        subscriber.onMessage(record);

        verify(streamOperations, times(1)).add(any(MapRecord.class));
        verify(streamOperations).acknowledge("aiot:stream:telemetry",
                "aiot-device-service-telemetry-group", RecordId.of("2-0"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void onMessage_shouldKeepPendingWhenDlqPublishFailed() throws Exception {
        MapRecord<String, String, String> record = mock(MapRecord.class);
        when(record.getId()).thenReturn(RecordId.of("4-0"));
        when(record.getStream()).thenReturn("aiot:stream:telemetry");
        DeviceEvent event = DeviceEvent.builder()
                .eventId("evt-4")
                .eventType(DeviceEventType.TELEMETRY_PROPERTY_REPORT)
                .deviceId("gdev-4")
                .payload(Map.of("properties", Map.of("temp", 2)))
                .build();
        when(record.getValue()).thenReturn(Map.of("payload", objectMapper.writeValueAsString(event)));
        when(deviceTelemetryService.persist(any(DeviceEvent.class))).thenThrow(new RuntimeException("db down"));
        when(streamOperations.add(any(MapRecord.class))).thenThrow(new RuntimeException("dlq down"));

        assertThrows(RuntimeException.class, () -> subscriber.onMessage(record));

        verify(streamOperations, never()).acknowledge(eq("aiot:stream:telemetry"),
                eq("aiot-device-service-telemetry-group"), any(RecordId.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void onMessage_shouldAckAndSkipWhenPayloadMissing() {
        MapRecord<String, String, String> record = mock(MapRecord.class);
        when(record.getId()).thenReturn(RecordId.of("3-0"));
        when(record.getStream()).thenReturn("aiot:stream:telemetry");
        Map<String, String> value = new HashMap<>();
        value.put("payload", null);
        when(record.getValue()).thenReturn(value);

        subscriber.onMessage(record);

        verify(deviceTelemetryService, never()).persist(any(DeviceEvent.class));
        verify(streamOperations).acknowledge("aiot:stream:telemetry",
                "aiot-device-service-telemetry-group", RecordId.of("3-0"));
        verify(streamOperations, never()).add(any(MapRecord.class));
    }
}

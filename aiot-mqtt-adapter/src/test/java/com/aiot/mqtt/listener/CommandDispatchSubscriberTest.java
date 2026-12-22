package com.aiot.mqtt.listener;

import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.mqtt.client.DeviceCommandDispatchClient;
import com.aiot.mqtt.dto.CommandDispatchMessage;
import com.aiot.mqtt.service.DownlinkPublisher;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class CommandDispatchSubscriberTest {

    private StringRedisTemplate stringRedisTemplate;
    private StreamOperations<String, Object, Object> streamOperations;
    private DownlinkPublisher downlinkPublisher;
    private DeviceCommandDispatchClient dispatchClient;
    private CommandDispatchSubscriber subscriber;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        stringRedisTemplate = mock(StringRedisTemplate.class);
        streamOperations = mock(StreamOperations.class);
        when(stringRedisTemplate.opsForStream()).thenReturn(streamOperations);
        downlinkPublisher = mock(DownlinkPublisher.class);
        dispatchClient = mock(DeviceCommandDispatchClient.class);
        subscriber = new CommandDispatchSubscriber(
                objectMapper,
                stringRedisTemplate,
                downlinkPublisher,
                dispatchClient,
                new SimpleMeterRegistry(),
                "aiot:stream:device-event",
                "aiot:stream:device-event:dlq",
                "aiot-mqtt-adapter-group",
                3,
                0L
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void onMessage_shouldPublishDownlinkAndBackfillMessageId() throws Exception {
        when(downlinkPublisher.publishCommand(any(CommandDispatchMessage.class))).thenReturn("mid-1");
        MapRecord<String, String, String> record = commandDispatchRecord("10-0");

        subscriber.onMessage(record);

        verify(downlinkPublisher).publishCommand(any(CommandDispatchMessage.class));
        verify(dispatchClient).markDispatched("cid-1", "mid-1");
        verify(streamOperations).acknowledge("aiot:stream:device-event", "aiot-mqtt-adapter-group", RecordId.of("10-0"));
        verify(streamOperations, never()).add(any(MapRecord.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void onMessage_shouldRetryThenPublishDlqWhenDownlinkFails() throws Exception {
        when(downlinkPublisher.publishCommand(any(CommandDispatchMessage.class))).thenThrow(new MqttException(1));
        when(streamOperations.add(any(MapRecord.class))).thenReturn(RecordId.of("99-0"));
        MapRecord<String, String, String> record = commandDispatchRecord("11-0");

        subscriber.onMessage(record);

        verify(downlinkPublisher, times(3)).publishCommand(any(CommandDispatchMessage.class));
        verify(dispatchClient, never()).markDispatched(anyString(), anyString());
        verify(streamOperations, times(1)).add(any(MapRecord.class));
        verify(streamOperations).acknowledge("aiot:stream:device-event", "aiot-mqtt-adapter-group", RecordId.of("11-0"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void onMessage_shouldIgnoreNonCommandDispatchEvent() throws Exception {
        DeviceEvent event = DeviceEvent.builder()
                .eventId("evt-t")
                .eventType(DeviceEventType.TELEMETRY_PROPERTY_REPORT)
                .deviceId("gdev-1")
                .timestamp(System.currentTimeMillis())
                .payload(Map.of("temperature", 20))
                .build();
        MapRecord<String, String, String> record = record("12-0", objectMapper.writeValueAsString(event));

        subscriber.onMessage(record);

        verifyNoInteractions(downlinkPublisher);
        verifyNoInteractions(dispatchClient);
        verify(streamOperations).acknowledge("aiot:stream:device-event", "aiot-mqtt-adapter-group", RecordId.of("12-0"));
        verify(streamOperations, never()).add(any(MapRecord.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void onMessage_shouldBuildDownlinkPayloadFromEventFields() throws Exception {
        when(downlinkPublisher.publishCommand(any(CommandDispatchMessage.class))).thenReturn("mid-2");
        MapRecord<String, String, String> record = commandDispatchRecord("13-0");

        subscriber.onMessage(record);

        org.mockito.ArgumentCaptor<CommandDispatchMessage> captor =
                org.mockito.ArgumentCaptor.forClass(CommandDispatchMessage.class);
        verify(downlinkPublisher).publishCommand(captor.capture());
        CommandDispatchMessage message = captor.getValue();
        assertEquals("cid-1", message.getCommandId());
        assertEquals("gdev-1", message.getDeviceId());
        assertEquals("pk-1", message.getProductKey());
        assertEquals("dn-1", message.getDeviceName());
        assertEquals("property.set", message.getCommandName());
        assertEquals("SENT", message.getStatus());
        assertEquals(1, ((Number) message.getParams().get("power")).intValue());
    }

    @SuppressWarnings("unchecked")
    private MapRecord<String, String, String> commandDispatchRecord(String recordId) throws Exception {
        Map<String, Object> payload = new HashMap<>();
        payload.put("commandId", "cid-1");
        payload.put("deviceId", "gdev-1");
        payload.put("productKey", "pk-1");
        payload.put("deviceName", "dn-1");
        payload.put("commandName", "property.set");
        payload.put("params", Map.of("power", 1));
        payload.put("status", "SENT");
        DeviceEvent event = DeviceEvent.builder()
                .eventId("evt-1")
                .eventType(DeviceEventType.COMMAND_DISPATCH)
                .deviceId("gdev-1")
                .timestamp(System.currentTimeMillis())
                .traceId("trace-1")
                .payload(payload)
                .build();
        return record(recordId, objectMapper.writeValueAsString(event));
    }

    @SuppressWarnings("unchecked")
    private MapRecord<String, String, String> record(String recordId, String body) {
        MapRecord<String, String, String> record = mock(MapRecord.class);
        when(record.getId()).thenReturn(RecordId.of(recordId));
        when(record.getStream()).thenReturn("aiot:stream:device-event");
        when(record.getValue()).thenReturn(Map.of("payload", body));
        return record;
    }
}

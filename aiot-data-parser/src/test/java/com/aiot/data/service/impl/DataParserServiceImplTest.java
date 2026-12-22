package com.aiot.data.service.impl;

import com.aiot.common.config.RedisUtils;
import com.aiot.common.event.DeviceEventType;
import com.aiot.common.exception.BusinessException;
import com.aiot.data.dto.ParserIngressRequest;
import com.aiot.data.dto.ParserPublishResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class DataParserServiceImplTest {

    private static final String STREAM_KEY = "aiot:stream:device-event";
    private static final String TELEMETRY_STREAM_KEY = "aiot:stream:telemetry";

    private final RedisUtils redisUtils = mock(RedisUtils.class);
    private final ObjectMapper objectMapper = new ObjectMapper();

    private DataParserServiceImpl service() {
        return new DataParserServiceImpl(objectMapper, redisUtils, STREAM_KEY, TELEMETRY_STREAM_KEY);
    }

    private ParserIngressRequest request(String payload) {
        ParserIngressRequest request = new ParserIngressRequest();
        request.setDeviceId("dev-1");
        request.setPayload(payload);
        return request;
    }

    @Test
    void shouldThrowWhenRequestIsNull() {
        assertThatThrownBy(() -> service().parseAndPublish(null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("deviceId 与 payload 不能为空");
    }

    @Test
    void shouldThrowWhenDeviceIdIsBlank() {
        ParserIngressRequest request = request("online");
        request.setDeviceId(" ");

        assertThatThrownBy(() -> service().parseAndPublish(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("deviceId 与 payload 不能为空");
    }

    @Test
    void shouldThrowWhenPayloadIsBlank() {
        ParserIngressRequest request = request(" ");

        assertThatThrownBy(() -> service().parseAndPublish(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("deviceId 与 payload 不能为空");
    }

    @Test
    void shouldResolveOnlineForPayloadOnline() {
        ParserIngressRequest request = request("online");
        request.setMessageId("msg-1");
        request.setTimestamp(123456789L);

        ParserPublishResponse response = service().parseAndPublish(request);

        assertThat(response.getEventType()).isEqualTo(DeviceEventType.DEVICE_ONLINE.name());
        assertThat(response.getEventId()).isEqualTo("msg-1");
        assertThat(response.getDeviceId()).isEqualTo("dev-1");
        assertThat(response.getStreamKey()).isEqualTo(STREAM_KEY);
        assertThat(response.getTimestamp()).isEqualTo(123456789L);
    }

    @Test
    void shouldResolveOnlineForPayloadOne() {
        ParserPublishResponse response = service().parseAndPublish(request("1"));

        assertThat(response.getEventType()).isEqualTo(DeviceEventType.DEVICE_ONLINE.name());
    }

    @Test
    void shouldResolveOfflineForPayloadOffline() {
        ParserPublishResponse response = service().parseAndPublish(request("offline"));

        assertThat(response.getEventType()).isEqualTo(DeviceEventType.DEVICE_OFFLINE.name());
    }

    @Test
    void shouldResolveOfflineForPayloadZero() {
        ParserPublishResponse response = service().parseAndPublish(request("0"));

        assertThat(response.getEventType()).isEqualTo(DeviceEventType.DEVICE_OFFLINE.name());
    }

    @Test
    void shouldResolveOnlineForJsonStatusOnline() {
        ParserPublishResponse response = service().parseAndPublish(request("{\"status\":\"online\"}"));

        assertThat(response.getEventType()).isEqualTo(DeviceEventType.DEVICE_ONLINE.name());
    }

    @Test
    void shouldResolveOfflineForJsonStatusZero() {
        ParserPublishResponse response = service().parseAndPublish(request("{\"status\":\"0\"}"));

        assertThat(response.getEventType()).isEqualTo(DeviceEventType.DEVICE_OFFLINE.name());
    }

    @Test
    void shouldThrowWhenPayloadIsIllegal() {
        assertThatThrownBy(() -> service().parseAndPublish(request("unknown-status")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("仅支持 online/offline");
    }

    @Test
    void shouldGenerateUuidWhenMessageIdMissing() {
        ParserPublishResponse response = service().parseAndPublish(request("online"));

        assertThat(response.getEventId())
                .isNotBlank()
                .matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    }

    @Test
    void shouldPublishToStreamWithCorrectFieldsAndResponse() {
        ParserIngressRequest request = request("online");
        request.setMessageId("msg-1");
        request.setTimestamp(123456789L);

        ParserPublishResponse response = service().parseAndPublish(request);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> fieldsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(redisUtils).addToStream(eq(STREAM_KEY), fieldsCaptor.capture());
        Map<String, String> fields = fieldsCaptor.getValue();

        assertThat(fields.get("eventId")).isEqualTo("msg-1");
        assertThat(fields.get("eventType")).isEqualTo(DeviceEventType.DEVICE_ONLINE.name());
        assertThat(fields.get("deviceId")).isEqualTo("dev-1");
        assertThat(fields.get("payload"))
                .contains("\"eventId\":\"msg-1\"")
                .contains("\"eventType\":\"DEVICE_ONLINE\"")
                .contains("\"deviceId\":\"dev-1\"");
        assertThat(response.getEventId()).isEqualTo("msg-1");
        assertThat(response.getEventType()).isEqualTo(DeviceEventType.DEVICE_ONLINE.name());
        assertThat(response.getDeviceId()).isEqualTo("dev-1");
        assertThat(response.getStreamKey()).isEqualTo(STREAM_KEY);
        assertThat(response.getTimestamp()).isEqualTo(123456789L);
    }

    @Test
    void shouldRouteToTelemetryStreamWhenTopicMatchesPropertyPost() {
        ParserIngressRequest request = new ParserIngressRequest();
        request.setDeviceId("dev-1");
        request.setTopic("/sys/pk/dn/thing/event/property/post");
        request.setPayload("{\"temp\":26.5}");

        ParserPublishResponse response = service().parseAndPublish(request);

        assertThat(response.getEventType()).isEqualTo(DeviceEventType.TELEMETRY_PROPERTY_REPORT.name());
        assertThat(response.getStreamKey()).isEqualTo(TELEMETRY_STREAM_KEY);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> fieldsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(redisUtils).addToStream(eq(TELEMETRY_STREAM_KEY), fieldsCaptor.capture());
        assertThat(fieldsCaptor.getValue().get("eventType")).isEqualTo(DeviceEventType.TELEMETRY_PROPERTY_REPORT.name());
        verify(redisUtils, never()).addToStream(eq(STREAM_KEY), any());
    }

    @Test
    void shouldDetectTelemetryWhenPayloadContainsProperties() {
        ParserIngressRequest request = new ParserIngressRequest();
        request.setDeviceId("dev-1");
        request.setPayload("{\"productKey\":\"pk\",\"deviceName\":\"dn\",\"properties\":{\"temp\":26.5}}");

        ParserPublishResponse response = service().parseAndPublish(request);

        assertThat(response.getEventType()).isEqualTo(DeviceEventType.TELEMETRY_PROPERTY_REPORT.name());
        assertThat(response.getStreamKey()).isEqualTo(TELEMETRY_STREAM_KEY);
    }

    @Test
    void shouldNotWriteDeviceEventStreamWhenTelemetry() {
        ParserIngressRequest request = new ParserIngressRequest();
        request.setDeviceId("dev-1");
        request.setTopic("/sys/pk/dn/thing/event/property/post");
        request.setPayload("{\"temp\":26.5}");

        service().parseAndPublish(request);

        verify(redisUtils, never()).addToStream(eq(STREAM_KEY), any());
    }

    @Test
    void shouldParseProductKeyAndDeviceNameFromTopicForTelemetry() {
        ParserIngressRequest request = new ParserIngressRequest();
        request.setDeviceId("dev-1");
        request.setTopic("/sys/pk-001/dn-abc/thing/event/property/post");
        request.setTimestamp(1735000000000L);
        request.setPayload("{\"properties\":{\"temp\":26.5}}");

        service().parseAndPublish(request);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> fieldsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(redisUtils).addToStream(eq(TELEMETRY_STREAM_KEY), fieldsCaptor.capture());
        String payloadJson = fieldsCaptor.getValue().get("payload");
        assertThat(payloadJson)
                .contains("\"productKey\":\"pk-001\"")
                .contains("\"deviceName\":\"dn-abc\"")
                .contains("\"temp\":26.5")
                .contains("\"timestamp\":1735000000000");
    }
}

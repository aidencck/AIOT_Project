package com.aiot.data.service.impl;

import com.aiot.common.config.RedisUtils;
import com.aiot.common.event.DeviceEventType;
import com.aiot.common.exception.BusinessException;
import com.aiot.data.dto.ParserIngressRequest;
import com.aiot.data.dto.ParserPublishResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class DataParserServiceImplExtraTest {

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

    private Map<String, String> captureFields(String streamKey) {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> captor = ArgumentCaptor.forClass(Map.class);
        verify(redisUtils).addToStream(eq(streamKey), captor.capture());
        return captor.getValue();
    }

    @Test
    void shouldDefaultTelemetryStreamWithThreeArgConstructor() {
        RedisUtils localRedis = mock(RedisUtils.class);
        DataParserServiceImpl service = new DataParserServiceImpl(objectMapper, localRedis, STREAM_KEY);

        ParserIngressRequest request = new ParserIngressRequest();
        request.setDeviceId("dev-1");
        request.setTopic("/sys/pk/dn/thing/event/property/post");
        request.setPayload("{\"temp\":1}");

        ParserPublishResponse response = service.parseAndPublish(request);

        assertThat(response.getStreamKey()).isEqualTo(TELEMETRY_STREAM_KEY);
        verify(localRedis).addToStream(eq(TELEMETRY_STREAM_KEY), any());
    }

    @Test
    void shouldDetectTelemetryForPropertyPostSuffixTopic() {
        ParserIngressRequest request = new ParserIngressRequest();
        request.setDeviceId("dev-1");
        request.setTopic("pk/dn/property/post");
        request.setPayload("x");

        ParserPublishResponse response = service().parseAndPublish(request);

        assertThat(response.getEventType()).isEqualTo(DeviceEventType.TELEMETRY_PROPERTY_REPORT.name());
        assertThat(response.getStreamKey()).isEqualTo(TELEMETRY_STREAM_KEY);
        assertThat(captureFields(TELEMETRY_STREAM_KEY).get("payload"))
                .contains("\"productKey\":null")
                .contains("\"deviceName\":null");
    }

    @Test
    void shouldThrowWhenJsonStatusUnrecognized() {
        assertThatThrownBy(() -> service().parseAndPublish(request("{\"status\":\"weird\"}")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("仅支持 online/offline");
    }

    @Test
    void shouldThrowWhenJsonHasNoStatus() {
        assertThatThrownBy(() -> service().parseAndPublish(request("{\"foo\":\"bar\"}")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("仅支持 online/offline");
    }

    @Test
    void shouldUseCurrentTimeWhenTimestampMissing() {
        ParserPublishResponse response = service().parseAndPublish(request("online"));

        assertThat(response.getTimestamp()).isNotNull().isGreaterThan(0L);
    }

    @Test
    void shouldPropagateTraceIdFromMdcWhenRequestMissing() {
        MDC.put("traceId", "mdc-trace-1");
        try {
            ParserIngressRequest request = request("online");
            request.setMessageId("m1");

            service().parseAndPublish(request);

            assertThat(captureFields(STREAM_KEY).get("payload")).contains("\"traceId\":\"mdc-trace-1\"");
        } finally {
            MDC.remove("traceId");
        }
    }

    @Test
    void shouldThrowWhenStreamWriteFails() {
        RedisUtils failingRedis = mock(RedisUtils.class);
        doThrow(new RuntimeException("redis down")).when(failingRedis).addToStream(anyString(), any());
        DataParserServiceImpl service = new DataParserServiceImpl(objectMapper, failingRedis, STREAM_KEY, TELEMETRY_STREAM_KEY);

        assertThatThrownBy(() -> service.parseAndPublish(request("online")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("解析结果写入事件流失败");
    }

    @Test
    void shouldLeaveProductKeyAndDeviceNameNullWhenTopicNotSysFormat() {
        ParserIngressRequest request = new ParserIngressRequest();
        request.setDeviceId("dev-1");
        request.setTopic("custom/topic/thing/event/property/post");
        request.setPayload("{\"temp\":1}");

        service().parseAndPublish(request);

        assertThat(captureFields(TELEMETRY_STREAM_KEY).get("payload"))
                .contains("\"productKey\":null")
                .contains("\"deviceName\":null");
    }

    @Test
    void shouldTakeProductKeyFromPayloadAndDeviceNameFromTopic() {
        ParserIngressRequest request = new ParserIngressRequest();
        request.setDeviceId("dev-1");
        request.setTopic("/sys/pk2/dn2/thing/event/property/post");
        request.setPayload("{\"productKey\":\"pk-payload\",\"properties\":{\"a\":1}}");

        service().parseAndPublish(request);

        assertThat(captureFields(TELEMETRY_STREAM_KEY).get("payload"))
                .contains("\"productKey\":\"pk-payload\"")
                .contains("\"deviceName\":\"dn2\"");
    }

    @Test
    void shouldIgnorePropertiesWhenNotMap() {
        ParserIngressRequest request = new ParserIngressRequest();
        request.setDeviceId("dev-1");
        request.setTopic("/sys/pk/dn/thing/event/property/post");
        request.setPayload("{\"properties\":\"notmap\"}");

        service().parseAndPublish(request);

        assertThat(captureFields(TELEMETRY_STREAM_KEY).get("payload")).contains("\"properties\":{}");
    }

    @Test
    void shouldFallbackToTopicWhenPayloadValuesBlank() {
        ParserIngressRequest request = new ParserIngressRequest();
        request.setDeviceId("dev-1");
        request.setTopic("/sys/pkX/dnX/thing/event/property/post");
        request.setPayload("{\"productKey\":\"\",\"deviceName\":\"\",\"properties\":{\"a\":1}}");

        service().parseAndPublish(request);

        assertThat(captureFields(TELEMETRY_STREAM_KEY).get("payload"))
                .contains("\"productKey\":\"pkX\"")
                .contains("\"deviceName\":\"dnX\"");
    }
}

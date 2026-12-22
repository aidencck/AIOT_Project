package com.aiot.data.service.impl;

import com.aiot.common.api.ResultCode;
import com.aiot.common.config.RedisUtils;
import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.common.exception.BusinessException;
import com.aiot.data.dto.ParserIngressRequest;
import com.aiot.data.dto.ParserPublishResponse;
import com.aiot.data.service.DataParserService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class DataParserServiceImpl implements DataParserService {

    /** 物模型属性上报 topic 片段，命中即判定为遥测事件。 */
    private static final String PROPERTY_POST_TOPIC_SEGMENT = "/thing/event/property/post";
    /** 兼容以 /property/post 结尾的简写 topic。 */
    private static final String PROPERTY_POST_TOPIC_SUFFIX = "/property/post";

    private final ObjectMapper objectMapper;
    private final RedisUtils redisUtils;
    private final String deviceEventStream;
    private final String telemetryStream;

    // Implements [D5/W2.3] 生产者侧事件分流：device-event 流与 telemetry 流解耦，遥测不再混入状态事件流。
    @Autowired
    public DataParserServiceImpl(
            ObjectMapper objectMapper,
            RedisUtils redisUtils,
            @Value("${aiot.events.device-status-stream:aiot:stream:device-event}") String deviceEventStream,
            @Value("${aiot.events.telemetry-stream:aiot:stream:telemetry}") String telemetryStream) {
        this.objectMapper = objectMapper;
        this.redisUtils = redisUtils;
        this.deviceEventStream = deviceEventStream;
        this.telemetryStream = telemetryStream;
    }

    /** 兼容既有 3 参构造调用，遥测流使用默认键。 */
    public DataParserServiceImpl(
            ObjectMapper objectMapper,
            RedisUtils redisUtils,
            String deviceEventStream) {
        this(objectMapper, redisUtils, deviceEventStream, "aiot:stream:telemetry");
    }

    @Override
    public ParserPublishResponse parseAndPublish(ParserIngressRequest request) {
        validate(request);
        DeviceEventType eventType = resolveEventType(request);
        long eventTs = request.getTimestamp() == null ? System.currentTimeMillis() : request.getTimestamp();
        String eventId = StringUtils.hasText(request.getMessageId()) ? request.getMessageId() : UUID.randomUUID().toString();
        Map<String, Object> normalizedPayload = buildNormalizedPayload(request, eventType);

        DeviceEvent event = DeviceEvent.builder()
                .eventId(eventId)
                .eventType(eventType)
                .deviceId(request.getDeviceId())
                .timestamp(eventTs)
                .source("aiot-data-parser")
                .traceId(StringUtils.hasText(request.getTraceId()) ? request.getTraceId() : MDC.get("traceId"))
                .version(1L)
                .payload(normalizedPayload)
                .build();

        // Implements [D5/W2.3] 路由决策：遥测写 telemetry 流，online/offline 仍写 device-event 流。
        String targetStream = eventType == DeviceEventType.TELEMETRY_PROPERTY_REPORT ? telemetryStream : deviceEventStream;

        try {
            String payloadJson = objectMapper.writeValueAsString(event);
            Map<String, String> fields = new HashMap<>();
            fields.put("eventId", eventId);
            fields.put("eventType", eventType.name());
            fields.put("deviceId", request.getDeviceId());
            fields.put("payload", payloadJson);
            redisUtils.addToStream(targetStream, fields);
        } catch (Exception ex) {
            throw new BusinessException(ResultCode.FAILED, "解析结果写入事件流失败");
        }

        ParserPublishResponse response = new ParserPublishResponse();
        response.setEventId(eventId);
        response.setEventType(eventType.name());
        response.setDeviceId(request.getDeviceId());
        response.setStreamKey(targetStream);
        response.setTimestamp(eventTs);
        return response;
    }

    private void validate(ParserIngressRequest request) {
        if (request == null || !StringUtils.hasText(request.getDeviceId()) || !StringUtils.hasText(request.getPayload())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "deviceId 与 payload 不能为空");
        }
    }

    // Implements [D5/W2.3] 遥测识别优先于 online/offline 判定，命中后不再走状态分支。
    private DeviceEventType resolveEventType(ParserIngressRequest request) {
        if (isTelemetry(request)) {
            return DeviceEventType.TELEMETRY_PROPERTY_REPORT;
        }
        String rawPayload = request.getPayload();
        String normalized = rawPayload.trim().toLowerCase(Locale.ROOT);
        if ("online".equals(normalized) || "1".equals(normalized)) {
            return DeviceEventType.DEVICE_ONLINE;
        }
        if ("offline".equals(normalized) || "0".equals(normalized)) {
            return DeviceEventType.DEVICE_OFFLINE;
        }
        Map<String, Object> payloadObj = parseJsonObject(rawPayload);
        if (payloadObj != null) {
            Object statusObj = payloadObj.get("status");
            if (statusObj != null) {
                String status = String.valueOf(statusObj).trim().toLowerCase(Locale.ROOT);
                if ("online".equals(status) || "1".equals(status)) {
                    return DeviceEventType.DEVICE_ONLINE;
                }
                if ("offline".equals(status) || "0".equals(status)) {
                    return DeviceEventType.DEVICE_OFFLINE;
                }
            }
        }
        throw new BusinessException(ResultCode.VALIDATE_FAILED, "仅支持 online/offline 或物模型属性上报");
    }

    /**
     * Implements [D5/W2.3] 遥测识别规则：topic 命中 property/post，或 payload 为合法 JSON 对象且含非空 properties。
     */
    private boolean isTelemetry(ParserIngressRequest request) {
        String topic = request.getTopic();
        if (StringUtils.hasText(topic)) {
            String trimmed = topic.trim();
            if (trimmed.contains(PROPERTY_POST_TOPIC_SEGMENT) || trimmed.endsWith(PROPERTY_POST_TOPIC_SUFFIX)) {
                return true;
            }
        }
        Map<String, Object> payloadObj = parseJsonObject(request.getPayload());
        if (payloadObj != null) {
            Object properties = payloadObj.get("properties");
            if (properties instanceof Map && !((Map<?, ?>) properties).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    private Map<String, Object> buildNormalizedPayload(ParserIngressRequest request, DeviceEventType eventType) {
        if (eventType == DeviceEventType.TELEMETRY_PROPERTY_REPORT) {
            return buildTelemetryPayload(request);
        }
        Map<String, Object> payload = new HashMap<>();
        payload.put("topic", request.getTopic());
        payload.put("rawPayload", request.getPayload());
        payload.put("normalizedStatus", eventType == DeviceEventType.DEVICE_ONLINE ? "online" : "offline");
        payload.put("source", request.getSource());
        return payload;
    }

    /**
     * Implements [D5/W2.3] 构建遥测归一化 payload：productKey/deviceName 优先取 payload，回退解析 topic；properties 直取上报值。
     */
    private Map<String, Object> buildTelemetryPayload(ParserIngressRequest request) {
        Map<String, Object> payloadObj = parseJsonObject(request.getPayload());
        String productKey = null;
        String deviceName = null;
        Map<String, Object> properties = new HashMap<>();
        if (payloadObj != null) {
            productKey = asNonBlankString(payloadObj.get("productKey"));
            deviceName = asNonBlankString(payloadObj.get("deviceName"));
            Object props = payloadObj.get("properties");
            if (props instanceof Map) {
                ((Map<?, ?>) props).forEach((key, value) -> {
                    if (key != null) {
                        properties.put(String.valueOf(key), value);
                    }
                });
            }
        }
        if (productKey == null || deviceName == null) {
            String[] segments = parseTopicDevice(request.getTopic());
            if (productKey == null) {
                productKey = segments[0];
            }
            if (deviceName == null) {
                deviceName = segments[1];
            }
        }
        long ts = request.getTimestamp() == null ? System.currentTimeMillis() : request.getTimestamp();
        Map<String, Object> payload = new HashMap<>();
        payload.put("productKey", productKey);
        payload.put("deviceName", deviceName);
        payload.put("properties", properties);
        payload.put("timestamp", ts);
        payload.put("topic", request.getTopic());
        payload.put("rawPayload", request.getPayload());
        return payload;
    }

    /**
     * 从 topic `/sys/{productKey}/{deviceName}/...` 解析 productKey/deviceName，解析失败返回 [null, null] 不报错。
     */
    private String[] parseTopicDevice(String topic) {
        if (!StringUtils.hasText(topic)) {
            return new String[]{null, null};
        }
        String[] parts = topic.trim().split("/");
        // 形如 "/sys/pk/dn/..." -> ["", "sys", "pk", "dn", ...]
        if (parts.length >= 4 && "sys".equals(parts[1])) {
            String productKey = StringUtils.hasText(parts[2]) ? parts[2] : null;
            String deviceName = StringUtils.hasText(parts[3]) ? parts[3] : null;
            return new String[]{productKey, deviceName};
        }
        return new String[]{null, null};
    }

    private String asNonBlankString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value);
        return StringUtils.hasText(text) ? text : null;
    }

    /** 解析 payload 为 JSON 对象 Map；非对象或非法 JSON 时返回 null，不抛异常。 */
    private Map<String, Object> parseJsonObject(String rawPayload) {
        if (!StringUtils.hasText(rawPayload)) {
            return null;
        }
        try {
            return objectMapper.readValue(rawPayload, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception ignored) {
            return null;
        }
    }
}

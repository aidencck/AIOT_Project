package com.aiot.device.service.impl;

import com.aiot.common.event.DeviceEvent;
import com.aiot.device.dto.DeviceTelemetryResp;
import com.aiot.device.entity.Device;
import com.aiot.device.entity.DeviceTelemetry;
import com.aiot.device.repository.DeviceTelemetryRepository;
import com.aiot.device.service.DeviceTelemetryService;
import com.aiot.device.support.DeviceIdentityResolver;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Implements [D5/W2.3] 遥测持久化：物模型属性上报（TELEMETRY_PROPERTY_REPORT）落库与查询。
 *
 * <p>幂等：以 event_id 为唯一键，先查后插；并发下依赖唯一索引，插入冲突（DuplicateKeyException）
 * 亦视为重复上报，计数跳过而不抛出，保证消费链路幂等且可重放。</p>
 */
@Slf4j
@Service
public class DeviceTelemetryServiceImpl implements DeviceTelemetryService {

    private static final int DEFAULT_QUERY_LIMIT = 50;
    private static final int MAX_QUERY_LIMIT = 500;
    private static final String EMPTY_PROPERTIES_JSON = "{}";

    private static final String METRIC_PERSISTED = "aiot.device.telemetry.persisted.total";
    private static final String METRIC_DUPLICATE = "aiot.device.telemetry.duplicate.total";

    @Autowired
    private DeviceTelemetryRepository deviceTelemetryRepository;

    @Autowired
    private DeviceIdentityResolver deviceIdentityResolver;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MeterRegistry meterRegistry;

    @Override
    public boolean persist(DeviceEvent event) {
        if (event == null || !StringUtils.hasText(event.getDeviceId())) {
            return false;
        }
        // Implements [D5/W2.3]：按 event_id 幂等去重，重复上报直接跳过
        if (deviceTelemetryRepository.selectByEventId(event.getEventId()) != null) {
            increment(METRIC_DUPLICATE);
            log.info("Skip duplicate telemetry event, eventId={}, deviceId={}", event.getEventId(), event.getDeviceId());
            return false;
        }
        Map<String, Object> payload = toMap(event.getPayload());
        LocalDateTime eventTime = resolveEventTime(payload.get("timestamp"), event.getTimestamp());
        LocalDateTime now = LocalDateTime.now();

        DeviceTelemetry entity = new DeviceTelemetry();
        entity.setId(IdWorker.getIdStr());
        entity.setEventId(event.getEventId());
        entity.setDeviceId(event.getDeviceId());
        entity.setProductKey(asText(payload.get("productKey")));
        entity.setDeviceName(asText(payload.get("deviceName")));
        entity.setPropertiesJson(writeProperties(payload.get("properties")));
        entity.setEventTime(eventTime);
        entity.setTraceId(event.getTraceId());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        entity.setIsDeleted(0);
        try {
            deviceTelemetryRepository.insert(entity);
        } catch (DuplicateKeyException ex) {
            // 并发竞态：唯一索引兜底，等价于重复上报
            increment(METRIC_DUPLICATE);
            log.warn("Duplicate telemetry event on insert, eventId={}, deviceId={}",
                    event.getEventId(), event.getDeviceId());
            return false;
        }
        increment(METRIC_PERSISTED);
        return true;
    }

    @Override
    public List<DeviceTelemetryResp> query(String deviceId, LocalDateTime from, LocalDateTime to, Integer limit) {
        int size = (limit == null || limit <= 0) ? DEFAULT_QUERY_LIMIT : Math.min(limit, MAX_QUERY_LIMIT);
        // Implements [D5/W2.3]：查询前校验设备归属，遥测数据按设备全局 ID 归一
        Device device = deviceIdentityResolver.requireByIdentity(deviceId, "设备不存在");
        String resolved = deviceIdentityResolver.resolveGlobalDeviceId(device);
        String queryDeviceId = StringUtils.hasText(resolved) ? resolved : deviceId;
        List<DeviceTelemetry> rows = deviceTelemetryRepository.selectByDeviceAndTimeRange(queryDeviceId, from, to, size);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        List<DeviceTelemetryResp> result = new ArrayList<>(rows.size());
        for (DeviceTelemetry row : rows) {
            result.add(toResp(row));
        }
        return result;
    }

    private LocalDateTime resolveEventTime(Object payloadTimestamp, Long fallbackTimestamp) {
        Long millis = asLong(payloadTimestamp);
        if (millis == null) {
            millis = fallbackTimestamp;
        }
        if (millis == null) {
            return LocalDateTime.now();
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault());
    }

    private String writeProperties(Object properties) {
        if (properties == null) {
            return EMPTY_PROPERTIES_JSON;
        }
        try {
            return objectMapper.writeValueAsString(properties);
        } catch (JsonProcessingException ex) {
            log.warn("Failed to serialize telemetry properties, fallback to empty json", ex);
            return EMPTY_PROPERTIES_JSON;
        }
    }

    private Map<String, Object> readJson(String json) {
        if (!StringUtils.hasText(json)) {
            return new HashMap<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception ex) {
            return new HashMap<>();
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

    private Long asLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private DeviceTelemetryResp toResp(DeviceTelemetry entity) {
        DeviceTelemetryResp resp = new DeviceTelemetryResp();
        resp.setEventId(entity.getEventId());
        resp.setDeviceId(entity.getDeviceId());
        resp.setProductKey(entity.getProductKey());
        resp.setDeviceName(entity.getDeviceName());
        resp.setProperties(readJson(entity.getPropertiesJson()));
        resp.setEventTime(entity.getEventTime());
        resp.setTraceId(entity.getTraceId());
        return resp;
    }

    private void increment(String metricName) {
        if (meterRegistry == null) {
            return;
        }
        Counter.builder(metricName).register(meterRegistry).increment();
    }
}

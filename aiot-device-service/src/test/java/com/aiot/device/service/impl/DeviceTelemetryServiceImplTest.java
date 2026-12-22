package com.aiot.device.service.impl;

import com.aiot.common.api.ResultCode;
import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.common.exception.BusinessException;
import com.aiot.device.dto.DeviceTelemetryResp;
import com.aiot.device.entity.Device;
import com.aiot.device.entity.DeviceTelemetry;
import com.aiot.device.repository.DeviceTelemetryRepository;
import com.aiot.device.support.DeviceIdentityResolver;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DeviceTelemetryServiceImplTest {

    private DeviceTelemetryRepository deviceTelemetryRepository;
    private DeviceIdentityResolver deviceIdentityResolver;
    private DeviceTelemetryServiceImpl telemetryService;

    @BeforeEach
    void setUp() {
        deviceTelemetryRepository = mock(DeviceTelemetryRepository.class);
        deviceIdentityResolver = mock(DeviceIdentityResolver.class);

        telemetryService = new DeviceTelemetryServiceImpl();
        ReflectionTestUtils.setField(telemetryService, "deviceTelemetryRepository", deviceTelemetryRepository);
        ReflectionTestUtils.setField(telemetryService, "deviceIdentityResolver", deviceIdentityResolver);
        ReflectionTestUtils.setField(telemetryService, "objectMapper", new ObjectMapper());
        ReflectionTestUtils.setField(telemetryService, "meterRegistry", new SimpleMeterRegistry());
    }

    @Test
    void persist_shouldInsertEntityWithParsedFields() {
        when(deviceTelemetryRepository.selectByEventId("evt-1")).thenReturn(null);

        Map<String, Object> properties = new HashMap<>();
        properties.put("temp", 26.5);
        properties.put("humidity", 60);
        Map<String, Object> payload = new HashMap<>();
        payload.put("productKey", "pk-1");
        payload.put("deviceName", "dn-1");
        payload.put("properties", properties);
        payload.put("timestamp", 1735000000000L);
        DeviceEvent event = DeviceEvent.builder()
                .eventId("evt-1")
                .eventType(DeviceEventType.TELEMETRY_PROPERTY_REPORT)
                .deviceId("gdev-1")
                .timestamp(1735000000000L)
                .traceId("trace-1")
                .payload(payload)
                .build();

        boolean persisted = telemetryService.persist(event);

        assertTrue(persisted);
        ArgumentCaptor<DeviceTelemetry> captor = ArgumentCaptor.forClass(DeviceTelemetry.class);
        verify(deviceTelemetryRepository).insert(captor.capture());
        DeviceTelemetry inserted = captor.getValue();
        assertNotNull(inserted.getId());
        assertEquals("evt-1", inserted.getEventId());
        assertEquals("gdev-1", inserted.getDeviceId());
        assertEquals("pk-1", inserted.getProductKey());
        assertEquals("dn-1", inserted.getDeviceName());
        assertEquals(0, inserted.getIsDeleted());
        assertEquals("trace-1", inserted.getTraceId());
        assertTrue(inserted.getPropertiesJson().contains("temp"));
        assertEquals(LocalDateTime.ofInstant(Instant.ofEpochMilli(1735000000000L), ZoneId.systemDefault()),
                inserted.getEventTime());
    }

    @Test
    void persist_shouldSkipWhenEventIdAlreadyPersisted() {
        when(deviceTelemetryRepository.selectByEventId("evt-1")).thenReturn(new DeviceTelemetry());
        DeviceEvent event = DeviceEvent.builder()
                .eventId("evt-1")
                .deviceId("gdev-1")
                .payload(Map.of())
                .build();

        assertFalse(telemetryService.persist(event));

        verify(deviceTelemetryRepository, never()).insert(any(DeviceTelemetry.class));
    }

    @Test
    void persist_shouldTreatDuplicateKeyExceptionAsDuplicate() {
        when(deviceTelemetryRepository.selectByEventId("evt-1")).thenReturn(null);
        when(deviceTelemetryRepository.insert(any(DeviceTelemetry.class)))
                .thenThrow(new DuplicateKeyException("uk_device_telemetry_event"));
        DeviceEvent event = DeviceEvent.builder()
                .eventId("evt-1")
                .deviceId("gdev-1")
                .payload(Map.of("properties", Map.of("temp", 1)))
                .build();

        assertFalse(telemetryService.persist(event));
    }

    @Test
    void persist_shouldPersistWhenProductKeyAndDeviceNameMissing() {
        when(deviceTelemetryRepository.selectByEventId("evt-2")).thenReturn(null);
        DeviceEvent event = DeviceEvent.builder()
                .eventId("evt-2")
                .deviceId("gdev-2")
                .payload(Map.of("timestamp", 1735000000000L))
                .build();

        assertTrue(telemetryService.persist(event));

        ArgumentCaptor<DeviceTelemetry> captor = ArgumentCaptor.forClass(DeviceTelemetry.class);
        verify(deviceTelemetryRepository).insert(captor.capture());
        DeviceTelemetry inserted = captor.getValue();
        assertNull(inserted.getProductKey());
        assertNull(inserted.getDeviceName());
        assertEquals("{}", inserted.getPropertiesJson());
        assertNotNull(inserted.getEventTime());
    }

    @Test
    void persist_shouldFallbackToEventTimestampWhenPayloadTimestampMissing() {
        when(deviceTelemetryRepository.selectByEventId("evt-3")).thenReturn(null);
        DeviceEvent event = DeviceEvent.builder()
                .eventId("evt-3")
                .deviceId("gdev-3")
                .timestamp(1735000000000L)
                .payload(Map.of("properties", Map.of("temp", 1)))
                .build();

        assertTrue(telemetryService.persist(event));

        ArgumentCaptor<DeviceTelemetry> captor = ArgumentCaptor.forClass(DeviceTelemetry.class);
        verify(deviceTelemetryRepository).insert(captor.capture());
        assertEquals(LocalDateTime.ofInstant(Instant.ofEpochMilli(1735000000000L), ZoneId.systemDefault()),
                captor.getValue().getEventTime());
    }

    @Test
    void persist_shouldReturnFalseWhenEventOrDeviceIdMissing() {
        assertFalse(telemetryService.persist(null));
        assertFalse(telemetryService.persist(DeviceEvent.builder()
                .eventId("evt-x")
                .payload(Map.of())
                .build()));

        verify(deviceTelemetryRepository, never()).insert(any(DeviceTelemetry.class));
    }

    @Test
    void query_shouldClampLimitToDefaultAndMax() {
        Device device = device("gdev-1");
        when(deviceIdentityResolver.requireByIdentity("dev-1", "设备不存在")).thenReturn(device);
        when(deviceIdentityResolver.resolveGlobalDeviceId(device)).thenReturn("gdev-1");
        when(deviceTelemetryRepository.selectByDeviceAndTimeRange(eq("gdev-1"), any(), any(), anyInt()))
                .thenReturn(List.of());

        telemetryService.query("dev-1", null, null, 0);
        telemetryService.query("dev-1", null, null, 1000);

        ArgumentCaptor<Integer> limitCaptor = ArgumentCaptor.forClass(Integer.class);
        verify(deviceTelemetryRepository, times(2))
                .selectByDeviceAndTimeRange(eq("gdev-1"), any(), any(), limitCaptor.capture());
        assertEquals(50, limitCaptor.getAllValues().get(0));
        assertEquals(500, limitCaptor.getAllValues().get(1));
    }

    @Test
    void query_shouldMapRowsToResp() {
        Device device = device("gdev-1");
        when(deviceIdentityResolver.requireByIdentity("dev-1", "设备不存在")).thenReturn(device);
        when(deviceIdentityResolver.resolveGlobalDeviceId(device)).thenReturn("gdev-1");

        DeviceTelemetry row = new DeviceTelemetry();
        row.setEventId("evt-1");
        row.setDeviceId("gdev-1");
        row.setProductKey("pk-1");
        row.setDeviceName("dn-1");
        row.setPropertiesJson("{\"temp\":26.5}");
        row.setEventTime(LocalDateTime.of(2025, 1, 1, 0, 0));
        row.setTraceId("trace-1");
        when(deviceTelemetryRepository.selectByDeviceAndTimeRange(eq("gdev-1"), any(), any(), anyInt()))
                .thenReturn(List.of(row));

        List<DeviceTelemetryResp> result = telemetryService.query("dev-1", null, null, null);

        assertEquals(1, result.size());
        DeviceTelemetryResp resp = result.get(0);
        assertEquals("evt-1", resp.getEventId());
        assertEquals("gdev-1", resp.getDeviceId());
        assertEquals(26.5, ((Number) resp.getProperties().get("temp")).doubleValue());
    }

    @Test
    void query_shouldThrowWhenDeviceNotFound() {
        when(deviceIdentityResolver.requireByIdentity("missing", "设备不存在"))
                .thenThrow(new BusinessException(ResultCode.VALIDATE_FAILED, "设备不存在"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> telemetryService.query("missing", null, null, 10));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
        verify(deviceTelemetryRepository, never())
                .selectByDeviceAndTimeRange(anyString(), any(), any(), anyInt());
    }

    private Device device(String globalDeviceId) {
        Device device = new Device();
        device.setId(globalDeviceId);
        device.setGlobalDeviceId(globalDeviceId);
        device.setProductKey("pk-1");
        device.setDeviceName("dn-1");
        return device;
    }
}

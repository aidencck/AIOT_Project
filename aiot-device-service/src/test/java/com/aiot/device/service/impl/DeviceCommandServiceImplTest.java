package com.aiot.device.service.impl;

import com.aiot.common.api.ResultCode;
import com.aiot.common.config.RedisUtils;
import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.common.exception.BusinessException;
import com.aiot.device.dto.CommandReq;
import com.aiot.device.dto.CommandResp;
import com.aiot.device.entity.Device;
import com.aiot.device.entity.DeviceCommand;
import com.aiot.device.repository.DeviceCommandRepository;
import com.aiot.device.service.DeviceShadowService;
import com.aiot.device.support.DeviceIdentityResolver;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings({"rawtypes", "unchecked"})
class DeviceCommandServiceImplTest {

    private DeviceCommandRepository deviceCommandRepository;
    private DeviceIdentityResolver deviceIdentityResolver;
    private DeviceShadowService deviceShadowService;
    private RedisUtils redisUtils;
    private ObjectMapper objectMapper;
    private DeviceCommandServiceImpl commandService;

    @BeforeEach
    void setUp() {
        deviceCommandRepository = mock(DeviceCommandRepository.class);
        deviceIdentityResolver = mock(DeviceIdentityResolver.class);
        deviceShadowService = mock(DeviceShadowService.class);
        redisUtils = mock(RedisUtils.class);
        objectMapper = new ObjectMapper();

        commandService = new DeviceCommandServiceImpl();
        ReflectionTestUtils.setField(commandService, "deviceCommandRepository", deviceCommandRepository);
        ReflectionTestUtils.setField(commandService, "deviceIdentityResolver", deviceIdentityResolver);
        ReflectionTestUtils.setField(commandService, "deviceShadowService", deviceShadowService);
        ReflectionTestUtils.setField(commandService, "redisUtils", redisUtils);
        ReflectionTestUtils.setField(commandService, "objectMapper", objectMapper);
        ReflectionTestUtils.setField(commandService, "meterRegistry", new SimpleMeterRegistry());
        ReflectionTestUtils.setField(commandService, "deviceEventStream", "aiot:stream:device-event");
    }

    @Test
    void submitCommand_shouldPersistDirectCommandAndPublishDispatchEvent() throws Exception {
        Device device = device("gdev-1");
        when(deviceIdentityResolver.requireByIdentity("dev-1", "设备不存在")).thenReturn(device);
        when(deviceIdentityResolver.resolveGlobalDeviceId(device)).thenReturn("gdev-1");

        CommandReq req = new CommandReq();
        req.setCommandName("switch");
        req.setParams(Map.of("power", 1));

        CommandResp resp = commandService.submitCommand("dev-1", req);

        assertNotNull(resp.getCommandId());
        assertEquals("SENT", resp.getStatus());

        ArgumentCaptor<DeviceCommand> commandCaptor = ArgumentCaptor.forClass(DeviceCommand.class);
        verify(deviceCommandRepository).insert(commandCaptor.capture());
        DeviceCommand inserted = commandCaptor.getValue();
        assertEquals("DIRECT", inserted.getSource());
        assertEquals("SENT", inserted.getStatus());
        assertEquals("gdev-1", inserted.getDeviceId());
        assertEquals("pk-1", inserted.getProductKey());
        assertEquals("dn-1", inserted.getDeviceName());
        assertTrue(inserted.getParamsJson().contains("power"));

        ArgumentCaptor<Map<String, String>> fieldsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(redisUtils).addToStream(eq("aiot:stream:device-event"), fieldsCaptor.capture());
        DeviceEvent event = objectMapper.readValue(fieldsCaptor.getValue().get("payload"), DeviceEvent.class);
        assertEquals(DeviceEventType.COMMAND_DISPATCH, event.getEventType());
        Map<String, Object> payload = (Map<String, Object>) event.getPayload();
        assertEquals(inserted.getCommandId(), payload.get("commandId"));
        assertEquals("gdev-1", payload.get("deviceId"));
    }

    @Test
    void submitCommand_shouldRejectWhenDeviceNotFound() {
        when(deviceIdentityResolver.requireByIdentity("missing", "设备不存在"))
                .thenThrow(new BusinessException(ResultCode.VALIDATE_FAILED, "设备不存在"));

        CommandReq req = new CommandReq();
        req.setCommandName("switch");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> commandService.submitCommand("missing", req));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
        verify(deviceCommandRepository, never()).insert(any(DeviceCommand.class));
        verify(redisUtils, never()).addToStream(anyString(), any());
    }

    @Test
    void submitCommand_shouldRejectBlankCommandName() {
        CommandReq req = new CommandReq();
        BusinessException ex = assertThrows(BusinessException.class,
                () -> commandService.submitCommand("dev-1", req));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
    }

    @Test
    void handleAck_shouldMarkAckedAndWriteBackReportedShadow() {
        DeviceCommand command = new DeviceCommand();
        command.setCommandId("cid-1");
        command.setDeviceId("gdev-1");
        command.setStatus("SENT");
        when(deviceCommandRepository.selectByCommandId("cid-1")).thenReturn(command);

        Map<String, Object> reported = new HashMap<>();
        reported.put("power", 1);
        Map<String, Object> payload = new HashMap<>();
        payload.put("commandId", "cid-1");
        payload.put("status", "SUCCESS");
        payload.put("reported", reported);
        DeviceEvent event = DeviceEvent.builder()
                .eventType(DeviceEventType.COMMAND_ACK)
                .deviceId("gdev-1")
                .payload(payload)
                .build();

        commandService.handleAck(event);

        verify(deviceCommandRepository).updateById(command);
        assertEquals("ACKED", command.getStatus());
        assertNotNull(command.getAckedAt());
        verify(deviceShadowService).updateReportedShadow(eq("gdev-1"), eq(reported), isNull());
    }

    @Test
    void handleAck_shouldMarkFailedWhenAckReportsFailure() {
        DeviceCommand command = new DeviceCommand();
        command.setCommandId("cid-2");
        command.setDeviceId("gdev-1");
        command.setStatus("SENT");
        when(deviceCommandRepository.selectByCommandId("cid-2")).thenReturn(command);

        Map<String, Object> payload = new HashMap<>();
        payload.put("commandId", "cid-2");
        payload.put("status", "FAILED");
        payload.put("errorMessage", "device busy");
        DeviceEvent event = DeviceEvent.builder()
                .eventType(DeviceEventType.COMMAND_ACK)
                .deviceId("gdev-1")
                .payload(payload)
                .build();

        commandService.handleAck(event);

        assertEquals("FAILED", command.getStatus());
        assertEquals("device busy", command.getErrorMessage());
        verify(deviceShadowService, never()).updateReportedShadow(anyString(), any(), any());
    }

    @Test
    void handleAck_shouldIgnoreWhenCommandNotFound() {
        when(deviceCommandRepository.selectByCommandId("unknown")).thenReturn(null);

        Map<String, Object> payload = new HashMap<>();
        payload.put("commandId", "unknown");
        DeviceEvent event = DeviceEvent.builder()
                .eventType(DeviceEventType.COMMAND_ACK)
                .deviceId("gdev-1")
                .payload(payload)
                .build();

        commandService.handleAck(event);

        verify(deviceCommandRepository, never()).updateById(any(DeviceCommand.class));
        verify(deviceShadowService, never()).updateReportedShadow(anyString(), any(), any());
    }

    @Test
    void handleShadowDispatch_shouldPersistShadowCommandAndPublishDispatchEvent() throws Exception {
        Device device = device("gdev-1");
        when(deviceIdentityResolver.findByIdentity("gdev-1")).thenReturn(device);

        Map<String, Object> delta = new HashMap<>();
        delta.put("power", 1);
        DeviceEvent event = DeviceEvent.builder()
                .eventType(DeviceEventType.SHADOW_COMMAND_DISPATCH)
                .deviceId("gdev-1")
                .payload(delta)
                .build();

        commandService.handleShadowDispatch(event);

        ArgumentCaptor<DeviceCommand> commandCaptor = ArgumentCaptor.forClass(DeviceCommand.class);
        verify(deviceCommandRepository).insert(commandCaptor.capture());
        DeviceCommand inserted = commandCaptor.getValue();
        assertEquals("SHADOW", inserted.getSource());
        assertEquals("SENT", inserted.getStatus());
        assertEquals("gdev-1", inserted.getDeviceId());
        assertTrue(inserted.getParamsJson().contains("power"));

        ArgumentCaptor<Map<String, String>> fieldsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(redisUtils).addToStream(eq("aiot:stream:device-event"), fieldsCaptor.capture());
        DeviceEvent published = objectMapper.readValue(fieldsCaptor.getValue().get("payload"), DeviceEvent.class);
        assertEquals(DeviceEventType.COMMAND_DISPATCH, published.getEventType());
        Map<String, Object> payload = (Map<String, Object>) published.getPayload();
        assertEquals(inserted.getCommandId(), payload.get("commandId"));
    }

    @Test
    void getCommand_shouldReturnRespForOwner() {
        DeviceCommand command = new DeviceCommand();
        command.setCommandId("cid-1");
        command.setDeviceId("gdev-1");
        command.setCommandName("switch");
        command.setStatus("ACKED");
        command.setParamsJson("{\"power\":1}");
        when(deviceCommandRepository.selectByCommandId("cid-1")).thenReturn(command);

        Device device = device("gdev-1");
        when(deviceIdentityResolver.requireByIdentity("dev-1", "设备不存在")).thenReturn(device);
        when(deviceIdentityResolver.resolveGlobalDeviceId(device)).thenReturn("gdev-1");

        var resp = commandService.getCommand("dev-1", "cid-1");

        assertEquals("cid-1", resp.getCommandId());
        assertEquals("ACKED", resp.getStatus());
        assertEquals(1, ((Number) resp.getParams().get("power")).intValue());
    }

    @Test
    void getCommand_shouldRejectWhenCommandNotOwnedByDevice() {
        DeviceCommand command = new DeviceCommand();
        command.setCommandId("cid-1");
        command.setDeviceId("gdev-other");
        when(deviceCommandRepository.selectByCommandId("cid-1")).thenReturn(command);

        Device device = device("gdev-1");
        when(deviceIdentityResolver.requireByIdentity("dev-1", "设备不存在")).thenReturn(device);
        when(deviceIdentityResolver.resolveGlobalDeviceId(device)).thenReturn("gdev-1");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> commandService.getCommand("dev-1", "cid-1"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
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

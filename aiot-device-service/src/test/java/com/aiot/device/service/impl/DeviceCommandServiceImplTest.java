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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings({"rawtypes", "unchecked"})
class DeviceCommandServiceImplTest {

    private DeviceCommandRepository deviceCommandRepository;
    private DeviceIdentityResolver deviceIdentityResolver;
    private DeviceShadowService deviceShadowService;
    private RedisUtils redisUtils;
    private ObjectMapper objectMapper;
    private SimpleMeterRegistry meterRegistry;
    private DeviceCommandServiceImpl commandService;

    @BeforeEach
    void setUp() {
        deviceCommandRepository = mock(DeviceCommandRepository.class);
        deviceIdentityResolver = mock(DeviceIdentityResolver.class);
        deviceShadowService = mock(DeviceShadowService.class);
        redisUtils = mock(RedisUtils.class);
        objectMapper = new ObjectMapper();
        meterRegistry = new SimpleMeterRegistry();

        commandService = new DeviceCommandServiceImpl();
        ReflectionTestUtils.setField(commandService, "deviceCommandRepository", deviceCommandRepository);
        ReflectionTestUtils.setField(commandService, "deviceIdentityResolver", deviceIdentityResolver);
        ReflectionTestUtils.setField(commandService, "deviceShadowService", deviceShadowService);
        ReflectionTestUtils.setField(commandService, "redisUtils", redisUtils);
        ReflectionTestUtils.setField(commandService, "objectMapper", objectMapper);
        ReflectionTestUtils.setField(commandService, "meterRegistry", meterRegistry);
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

    // ---- Implements [P0-C] 指令状态机跃迁白名单：合法跃迁 / 非法(终态)幂等忽略 ----

    @Test
    void handleAck_shouldTransitionPendingToAcked() {
        DeviceCommand command = command("cid-p2a", "PENDING");
        when(deviceCommandRepository.selectByCommandId("cid-p2a")).thenReturn(command);

        commandService.handleAck(ackEvent("cid-p2a", "SUCCESS", null));

        assertEquals("ACKED", command.getStatus());
        assertNotNull(command.getAckedAt());
        verify(deviceCommandRepository).updateById(command);
    }

    @Test
    void handleAck_shouldTransitionPendingToFailed() {
        DeviceCommand command = command("cid-p2f", "PENDING");
        when(deviceCommandRepository.selectByCommandId("cid-p2f")).thenReturn(command);

        commandService.handleAck(ackEvent("cid-p2f", "FAILED", "boom"));

        assertEquals("FAILED", command.getStatus());
        assertEquals("boom", command.getErrorMessage());
        verify(deviceCommandRepository).updateById(command);
    }

    @Test
    void handleAck_shouldIdempotentlyIgnoreWhenAlreadyAcked() {
        DeviceCommand command = command("cid-acked", "ACKED");
        when(deviceCommandRepository.selectByCommandId("cid-acked")).thenReturn(command);

        commandService.handleAck(ackEvent("cid-acked", "SUCCESS", null));

        // 终态 ACKED 不被再次回执改写：保持原状态、不落库、不触发影子回写
        assertEquals("ACKED", command.getStatus());
        assertNull(command.getAckedAt());
        verify(deviceCommandRepository, never()).updateById(any(DeviceCommand.class));
        verify(deviceShadowService, never()).updateReportedShadow(anyString(), any(), any());
        assertEquals(1.0, meterRegistry.get("aiot.device.command.ack.ignored.total").counter().count());
    }

    @Test
    void handleAck_shouldIdempotentlyIgnoreWhenTimedOut() {
        DeviceCommand command = command("cid-timeout", "TIMEOUT");
        when(deviceCommandRepository.selectByCommandId("cid-timeout")).thenReturn(command);

        commandService.handleAck(ackEvent("cid-timeout", "SUCCESS", null));

        assertEquals("TIMEOUT", command.getStatus());
        verify(deviceCommandRepository, never()).updateById(any(DeviceCommand.class));
        verify(deviceShadowService, never()).updateReportedShadow(anyString(), any(), any());
    }

    @Test
    void handleAck_shouldIdempotentlyIgnoreWhenAlreadyFailed() {
        DeviceCommand command = command("cid-failed", "FAILED");
        when(deviceCommandRepository.selectByCommandId("cid-failed")).thenReturn(command);

        commandService.handleAck(ackEvent("cid-failed", "SUCCESS", null));

        assertEquals("FAILED", command.getStatus());
        verify(deviceCommandRepository, never()).updateById(any(DeviceCommand.class));
    }

    @Test
    void handleAck_shouldIgnoreWhenCurrentStatusUnknownOrNull() {
        DeviceCommand command = command("cid-null", null);
        when(deviceCommandRepository.selectByCommandId("cid-null")).thenReturn(command);

        commandService.handleAck(ackEvent("cid-null", "SUCCESS", null));

        // 空/未知前驱态不参与跃迁白名单，保持原状态
        assertNull(command.getStatus());
        verify(deviceCommandRepository, never()).updateById(any(DeviceCommand.class));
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

    @Test
    void markDispatched_shouldBackfillMessageId() {
        when(deviceCommandRepository.updateMessageIdByCommandId("cid-1", "mid-1")).thenReturn(1);

        boolean updated = commandService.markDispatched("cid-1", "mid-1");

        assertTrue(updated);
        verify(deviceCommandRepository).updateMessageIdByCommandId("cid-1", "mid-1");
    }

    @Test
    void markDispatched_shouldReturnFalseWhenCommandNotFound() {
        when(deviceCommandRepository.updateMessageIdByCommandId("missing", "mid-1")).thenReturn(0);

        assertFalse(commandService.markDispatched("missing", "mid-1"));
    }

    @Test
    void markDispatched_shouldRejectBlankMessageId() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> commandService.markDispatched("cid-1", " "));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
        verify(deviceCommandRepository, never()).updateMessageIdByCommandId(anyString(), anyString());
    }

    @Test
    void concurrentDispatchAndAckShouldConvergeAllDevices() throws Exception {
        // Implements [AC-4.3]：千级设备并发「下行(SHADOW_COMMAND_DISPATCH) → 回执(COMMAND_ACK) → 收敛」
        // 等价断言（CI/本地可跑，无需真实栈）。校验：每台设备各落库一条指令、全部置 ACKED、
        // reported 按设备无交叉回写（并发下不串扰）。
        final int deviceCount = 1000;
        final int threads = 32;

        Map<String, DeviceCommand> insertedCommands = new ConcurrentHashMap<>();
        Map<String, Map<String, Object>> reportedByDevice = new ConcurrentHashMap<>();

        for (int i = 0; i < deviceCount; i++) {
            String gid = "gdev-" + i;
            when(deviceIdentityResolver.findByIdentity(gid)).thenReturn(device(gid));
        }
        // 捕获落库指令（并发安全），并使 handleAck 能按 commandId 取回
        doAnswer(invocation -> {
            DeviceCommand command = invocation.getArgument(0);
            insertedCommands.put(command.getCommandId(), command);
            return 1;
        }).when(deviceCommandRepository).insert(any(DeviceCommand.class));
        when(deviceCommandRepository.selectByCommandId(anyString()))
                .thenAnswer(invocation -> insertedCommands.get(invocation.getArgument(0)));
        doAnswer(invocation -> {
            reportedByDevice.put(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(deviceShadowService).updateReportedShadow(anyString(), any(), any());

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            // 阶段 1：并发下发（每台设备一个非空 delta → 产生一条下行指令）
            runConcurrently(pool, deviceCount, i -> {
                Map<String, Object> delta = new HashMap<>();
                delta.put("power", i);
                commandService.handleShadowDispatch(DeviceEvent.builder()
                        .eventType(DeviceEventType.SHADOW_COMMAND_DISPATCH)
                        .deviceId("gdev-" + i)
                        .payload(delta)
                        .build());
            });
            assertEquals(deviceCount, insertedCommands.size(), "每台设备应各落库一条下行指令");
            verify(redisUtils, times(deviceCount)).addToStream(eq("aiot:stream:device-event"), any());

            Map<String, DeviceCommand> commandByDevice = new HashMap<>();
            insertedCommands.values().forEach(command -> commandByDevice.put(command.getDeviceId(), command));

            // 阶段 2：并发回执（reported=desired → 触发 reported 回写）
            runConcurrently(pool, deviceCount, i -> {
                DeviceCommand command = commandByDevice.get("gdev-" + i);
                Map<String, Object> reported = new HashMap<>();
                reported.put("power", i);
                Map<String, Object> payload = new HashMap<>();
                payload.put("commandId", command.getCommandId());
                payload.put("status", "SUCCESS");
                payload.put("reported", reported);
                commandService.handleAck(DeviceEvent.builder()
                        .eventType(DeviceEventType.COMMAND_ACK)
                        .deviceId("gdev-" + i)
                        .payload(payload)
                        .build());
            });
        } finally {
            pool.shutdownNow();
        }

        // 断言：全量指令 ACKED + 逐设备 reported 精确回写（收敛且无交叉污染）
        insertedCommands.values().forEach(command ->
                assertEquals("ACKED", command.getStatus(), "指令应全部收敛为 ACKED: " + command.getCommandId()));
        assertEquals(deviceCount, reportedByDevice.size(), "每台设备都应完成 reported 回写");
        for (int i = 0; i < deviceCount; i++) {
            Map<String, Object> reported = reportedByDevice.get("gdev-" + i);
            assertNotNull(reported, "设备 gdev-" + i + " 缺少 reported 回写");
            assertEquals(i, ((Number) reported.get("power")).intValue(),
                    "设备 gdev-" + i + " 的 reported 与其他设备串扰");
        }
    }

    private void runConcurrently(ExecutorService pool, int count, IntConsumer task) throws Exception {
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            final int index = i;
            futures.add(pool.submit(() -> {
                task.accept(index);
                return null;
            }));
        }
        for (Future<?> future : futures) {
            future.get();
        }
    }

    private Device device(String globalDeviceId) {
        Device device = new Device();
        device.setId(globalDeviceId);
        device.setGlobalDeviceId(globalDeviceId);
        device.setProductKey("pk-1");
        device.setDeviceName("dn-1");
        return device;
    }

    // Implements [P0-C] 测试夹具：构造指定初始状态的指令与 COMMAND_ACK 事件
    private DeviceCommand command(String commandId, String status) {
        DeviceCommand command = new DeviceCommand();
        command.setCommandId(commandId);
        command.setDeviceId("gdev-1");
        command.setStatus(status);
        return command;
    }

    private DeviceEvent ackEvent(String commandId, String status, String errorMessage) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("commandId", commandId);
        if (status != null) {
            payload.put("status", status);
        }
        if (errorMessage != null) {
            payload.put("errorMessage", errorMessage);
        }
        return DeviceEvent.builder()
                .eventType(DeviceEventType.COMMAND_ACK)
                .deviceId("gdev-1")
                .payload(payload)
                .build();
    }
}

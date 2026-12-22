package com.aiot.device.service.impl;

import com.aiot.common.config.RedisUtils;
import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.device.entity.Device;
import com.aiot.device.entity.DeviceCommand;
import com.aiot.device.repository.DeviceCommandRepository;
import com.aiot.device.support.DeviceIdentityResolver;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Implements [D1/W2.2] 指令下发闭环集成测试（纯单测组合真实 Service + mock Redis/Repository）：
 * desired 变更 -&gt; 产生下发（COMMAND_DISPATCH / device_command 记录） -&gt; 设备 ack（COMMAND_ACK）
 * -&gt; 指令 ACKED -&gt; reported 回写后 delta=0。
 */
@SuppressWarnings({"rawtypes", "unchecked"})
class DeviceCommandLoopIntegrationTest {

    private static final String STREAM = "aiot:stream:device-event";

    private RedisUtils redisUtils;
    private RedisTemplate<String, Object> redisTemplate;
    private StringRedisTemplate stringRedisTemplate;
    private HashOperations<String, Object, Object> hashOps;
    private ObjectMapper objectMapper;
    private DeviceIdentityResolver deviceIdentityResolver;
    private DeviceCommandRepository deviceCommandRepository;

    private DeviceShadowServiceImpl shadowService;
    private DeviceCommandServiceImpl commandService;

    private Device device;

    @BeforeEach
    void setUp() {
        redisUtils = mock(RedisUtils.class);
        when(redisUtils.buildKey(anyString(), anyString(), anyString()))
                .thenAnswer(invocation -> String.format("aiot:%s:%s:%s",
                        invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2)));
        // Implements [R6] 影子 key 全局唯一（不带租户前缀）：读写统一走 buildGlobalKey，测试需同步 stub
        when(redisUtils.buildGlobalKey(anyString(), anyString(), anyString()))
                .thenAnswer(invocation -> String.format("aiot:%s:%s:%s",
                        invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2)));
        redisTemplate = mock(RedisTemplate.class);
        stringRedisTemplate = mock(StringRedisTemplate.class);
        hashOps = mock(HashOperations.class);
        when(stringRedisTemplate.opsForHash()).thenReturn(hashOps);
        objectMapper = new ObjectMapper();

        deviceIdentityResolver = mock(DeviceIdentityResolver.class);
        device = new Device();
        device.setId("gdev-1");
        device.setGlobalDeviceId("gdev-1");
        device.setProductKey("pk-1");
        device.setDeviceName("dn-1");
        when(deviceIdentityResolver.findByIdentity("gdev-1")).thenReturn(device);
        when(deviceIdentityResolver.requireByIdentity("dev-1", "设备不存在")).thenReturn(device);
        when(deviceIdentityResolver.requireByIdentity("gdev-1", "设备不存在")).thenReturn(device);
        when(deviceIdentityResolver.resolveGlobalDeviceId(device)).thenReturn("gdev-1");

        stubShadowState(Map.of("power", 0), Map.of("power", 1));

        shadowService = new DeviceShadowServiceImpl();
        ReflectionTestUtils.setField(shadowService, "redisUtils", redisUtils);
        ReflectionTestUtils.setField(shadowService, "redisTemplate", redisTemplate);
        ReflectionTestUtils.setField(shadowService, "stringRedisTemplate", stringRedisTemplate);
        ReflectionTestUtils.setField(shadowService, "objectMapper", objectMapper);
        ReflectionTestUtils.setField(shadowService, "deviceIdentityResolver", deviceIdentityResolver);
        ReflectionTestUtils.setField(shadowService, "deviceEventStream", STREAM);

        when(redisTemplate.execute(any(DefaultRedisScript.class), any(), any(), anyList(), any(Object[].class)))
                .thenReturn("1|5");

        deviceCommandRepository = mock(DeviceCommandRepository.class);
        commandService = new DeviceCommandServiceImpl();
        ReflectionTestUtils.setField(commandService, "deviceCommandRepository", deviceCommandRepository);
        ReflectionTestUtils.setField(commandService, "deviceIdentityResolver", deviceIdentityResolver);
        ReflectionTestUtils.setField(commandService, "deviceShadowService", shadowService);
        ReflectionTestUtils.setField(commandService, "redisUtils", redisUtils);
        ReflectionTestUtils.setField(commandService, "objectMapper", objectMapper);
        ReflectionTestUtils.setField(commandService, "meterRegistry", new SimpleMeterRegistry());
        ReflectionTestUtils.setField(commandService, "deviceEventStream", STREAM);
    }

    @Test
    void desiredChangeShouldDispatchAckAndConvergeShadowDelta() {
        // 1) desired 变更 -> 产生 SHADOW_COMMAND_DISPATCH 下行事件
        shadowService.updateDesiredShadow("dev-1", Map.of("power", 1), null);

        DeviceEvent dispatchEvent = publishedEvents().stream()
                .filter(event -> event.getEventType() == DeviceEventType.SHADOW_COMMAND_DISPATCH)
                .findFirst()
                .orElseThrow(() -> new AssertionError("未产生 SHADOW_COMMAND_DISPATCH 下发事件"));
        assertEquals("gdev-1", dispatchEvent.getDeviceId());

        // 2) 消费下行指令 -> 落库 device_command + 发布 COMMAND_DISPATCH
        commandService.handleShadowDispatch(dispatchEvent);

        ArgumentCaptor<DeviceCommand> commandCaptor = ArgumentCaptor.forClass(DeviceCommand.class);
        verify(deviceCommandRepository).insert(commandCaptor.capture());
        DeviceCommand inserted = commandCaptor.getValue();
        assertEquals("SHADOW", inserted.getSource());
        assertEquals("SENT", inserted.getStatus());
        assertEquals("gdev-1", inserted.getDeviceId());

        DeviceEvent downlink = publishedEvents().stream()
                .filter(event -> event.getEventType() == DeviceEventType.COMMAND_DISPATCH)
                .findFirst()
                .orElseThrow(() -> new AssertionError("未产生 COMMAND_DISPATCH 下行事件"));
        Map<String, Object> downlinkPayload = (Map<String, Object>) downlink.getPayload();
        assertEquals(inserted.getCommandId(), downlinkPayload.get("commandId"));

        // 3) 设备 ack（COMMAND_ACK）-> 指令 ACKED + 回写 reported
        when(deviceCommandRepository.selectByCommandId(inserted.getCommandId())).thenReturn(inserted);
        Map<String, Object> reported = new HashMap<>();
        reported.put("power", 1);
        Map<String, Object> ackPayload = new HashMap<>();
        ackPayload.put("commandId", inserted.getCommandId());
        ackPayload.put("status", "SUCCESS");
        ackPayload.put("reported", reported);
        DeviceEvent ackEvent = DeviceEvent.builder()
                .eventType(DeviceEventType.COMMAND_ACK)
                .deviceId("gdev-1")
                .payload(ackPayload)
                .build();

        commandService.handleAck(ackEvent);

        assertEquals("ACKED", inserted.getStatus());
        assertNotNull(inserted.getAckedAt());

        DeviceEvent reportedEvent = publishedEvents().stream()
                .filter(event -> event.getEventType() == DeviceEventType.SHADOW_REPORTED_UPDATED)
                .findFirst()
                .orElseThrow(() -> new AssertionError("未发生 reported 回写"));
        Map<String, Object> reportedPayload = (Map<String, Object>) reportedEvent.getPayload();
        assertEquals(1, ((Number) reportedPayload.get("power")).intValue());

        // 4) reported 回写后 delta 收敛为 0
        stubShadowState(Map.of("power", 1), Map.of("power", 1));
        Map<String, Object> shadow = shadowService.getDeviceShadow("dev-1");
        Map<String, Object> delta = (Map<String, Object>) shadow.get("delta");
        assertTrue(delta.isEmpty(), "reported 回写后 delta 应收敛为 0");
    }

    private void stubShadowState(Map<Object, Object> reported, Map<Object, Object> desired) {
        when(hashOps.entries("aiot:device:shadow:reported:gdev-1")).thenReturn(reported);
        when(hashOps.entries("aiot:device:shadow:desired:gdev-1")).thenReturn(desired);
        when(hashOps.entries("aiot:device:shadow:meta:gdev-1")).thenReturn(new LinkedHashMap<>());
    }

    private List<DeviceEvent> publishedEvents() {
        ArgumentCaptor<Map<String, String>> fieldsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(redisUtils, atLeastOnce()).addToStream(eq(STREAM), fieldsCaptor.capture());
        List<DeviceEvent> events = new ArrayList<>();
        for (Map<String, String> fields : fieldsCaptor.getAllValues()) {
            events.add(readEvent(fields.get("payload")));
        }
        return events;
    }

    private DeviceEvent readEvent(String json) {
        try {
            return objectMapper.readValue(json, DeviceEvent.class);
        } catch (Exception ex) {
            throw new IllegalStateException("解析设备事件失败", ex);
        }
    }
}

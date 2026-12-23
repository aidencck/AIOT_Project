package com.aiot.device.service.impl;

import com.aiot.common.api.ResultCode;
import com.aiot.common.config.RedisUtils;
import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.common.exception.BusinessException;
import com.aiot.device.dto.CommandReq;
import com.aiot.device.dto.CommandResp;
import com.aiot.device.dto.DeviceCommandResp;
import com.aiot.device.entity.Device;
import com.aiot.device.entity.DeviceCommand;
import com.aiot.device.repository.DeviceCommandRepository;
import com.aiot.device.repository.DeviceRepository;
import com.aiot.device.service.DeviceCommandService;
import com.aiot.device.service.DeviceShadowService;
import com.aiot.device.service.TenantActivationService;
import com.aiot.device.support.DeviceIdentityResolver;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Implements [D1/W2.2] 指令下发闭环：desired -&gt; downlink(COMMAND_DISPATCH) -&gt; ack(COMMAND_ACK) -&gt; 影子收敛。
 */
@Slf4j
@Service
public class DeviceCommandServiceImpl implements DeviceCommandService {

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_SENT = "SENT";
    private static final String STATUS_ACKED = "ACKED";
    private static final String STATUS_FAILED = "FAILED";
    private static final String STATUS_TIMEOUT = "TIMEOUT";
    private static final String SOURCE_SHADOW = "SHADOW";
    private static final String SOURCE_DIRECT = "DIRECT";
    private static final String SHADOW_COMMAND_NAME = "property.set";

    /**
     * Implements [P0-C]：handleAck 合法前驱状态白名单——仅 PENDING/SENT 可跃迁为终态(ACKED/FAILED)。
     *
     * <p>终态(ACKED/FAILED/TIMEOUT)与空/未知态不可再跃迁：重复或非法回执必须幂等忽略，
     * 保持原状态不变，禁止静默改写终态。</p>
     */
    private static final Set<String> ACKABLE_STATUSES = Set.of(STATUS_PENDING, STATUS_SENT);

    private static final String METRIC_SUBMITTED = "aiot.device.command.submitted.total";
    private static final String METRIC_ACKED = "aiot.device.command.acked.total";
    private static final String METRIC_FAILED = "aiot.device.command.failed.total";
    private static final String METRIC_TIMEOUT = "aiot.device.command.timeout.total";
    private static final String METRIC_ACK_IGNORED = "aiot.device.command.ack.ignored.total";

    @Autowired
    private DeviceCommandRepository deviceCommandRepository;

    @Autowired
    private DeviceRepository deviceRepository;

    @Autowired
    private DeviceIdentityResolver deviceIdentityResolver;

    @Autowired
    private DeviceShadowService deviceShadowService;

    @Autowired
    private TenantActivationService tenantActivationService;

    @Autowired
    private RedisUtils redisUtils;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MeterRegistry meterRegistry;

    @Value("${aiot.events.device-status-stream:aiot:stream:device-event}")
    private String deviceEventStream;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CommandResp submitCommand(String deviceId, CommandReq req) {
        if (req == null || !StringUtils.hasText(req.getCommandName())) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "commandName 不能为空");
        }
        Device device = deviceIdentityResolver.requireByIdentity(deviceId, "设备不存在");
        String globalDeviceId = deviceIdentityResolver.resolveGlobalDeviceId(device);
        Map<String, Object> params = toParamMap(req.getParams());

        DeviceCommand command = buildCommand(newCommandId(), globalDeviceId,
                device.getProductKey(), device.getDeviceName(), req.getCommandName(),
                params, SOURCE_DIRECT, resolveTraceId(req.getTraceId()));
        deviceCommandRepository.insert(command);
        increment(METRIC_SUBMITTED);
        publishCommandDispatch(command, params);

        log.info("Command submitted, commandId={}, deviceId={}, commandName={}",
                command.getCommandId(), globalDeviceId, req.getCommandName());
        CommandResp resp = new CommandResp();
        resp.setCommandId(command.getCommandId());
        resp.setStatus(command.getStatus());
        return resp;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleShadowDispatch(DeviceEvent event) {
        if (event == null || !StringUtils.hasText(event.getDeviceId())) {
            return;
        }
        Map<String, Object> delta = toParamMap(event.getPayload());
        if (delta.isEmpty()) {
            return;
        }
        Device device = deviceIdentityResolver.findByIdentity(event.getDeviceId());
        DeviceCommand command = buildCommand(newCommandId(), event.getDeviceId(),
                device == null ? null : device.getProductKey(),
                device == null ? null : device.getDeviceName(),
                SHADOW_COMMAND_NAME, delta, SOURCE_SHADOW, event.getTraceId());
        deviceCommandRepository.insert(command);
        increment(METRIC_SUBMITTED);
        publishCommandDispatch(command, delta);

        log.info("Shadow downlink command created, commandId={}, deviceId={}, deltaKeys={}",
                command.getCommandId(), event.getDeviceId(), delta.keySet());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void handleAck(DeviceEvent event) {
        if (event == null) {
            return;
        }
        Map<String, Object> payload = toParamMap(event.getPayload());
        String commandId = asText(payload.get("commandId"));
        if (!StringUtils.hasText(commandId)) {
            log.warn("COMMAND_ACK without commandId, deviceId={}", event.getDeviceId());
            return;
        }
        DeviceCommand command = deviceCommandRepository.selectByCommandId(commandId);
        if (command == null) {
            log.warn("COMMAND_ACK for unknown command, commandId={}", commandId);
            return;
        }
        String ackStatus = asText(payload.get("status"));
        String currentStatus = command.getStatus();
        // Implements [P0-C]：合法跃迁白名单——仅 PENDING/SENT 可跃迁为终态(ACKED/FAILED)；
        // 已处终态(ACKED/FAILED/TIMEOUT)或空/未知态的重复/非法回执一律幂等忽略，保持原状态不变，不抛异常。
        if (currentStatus == null || !ACKABLE_STATUSES.contains(currentStatus)) {
            increment(METRIC_ACK_IGNORED);
            log.warn("COMMAND_ACK ignored, illegal status transition, commandId={}, currentStatus={}, ackStatus={}",
                    commandId, currentStatus, ackStatus);
            return;
        }

        if (STATUS_FAILED.equalsIgnoreCase(ackStatus)) {
            command.setStatus(STATUS_FAILED);
            command.setErrorMessage(asText(payload.get("errorMessage")));
            command.setUpdatedAt(LocalDateTime.now());
            deviceCommandRepository.updateById(command);
            increment(METRIC_FAILED);
            log.warn("Command ack failed, commandId={}, error={}", commandId, command.getErrorMessage());
            return;
        }

        command.setStatus(STATUS_ACKED);
        command.setAckedAt(LocalDateTime.now());
        command.setUpdatedAt(LocalDateTime.now());
        deviceCommandRepository.updateById(command);
        increment(METRIC_ACKED);

        Map<String, Object> reported = toParamMap(payload.get("reported"));
        if (!reported.isEmpty()) {
            // Implements [D1/W2.2]：回写 reported 使 desired/reported delta 收敛为 0
            deviceShadowService.updateReportedShadow(command.getDeviceId(), reported, null);
        }
        // Implements [T3/GAP-04]：首条命令闭环（desired→ack→影子收敛）埋点，best-effort 不阻断主链路
        reportCommandLoopClosedSafely(command.getDeviceId());
        log.info("Command acked, commandId={}, deviceId={}", commandId, command.getDeviceId());
    }

    @Override
    public DeviceCommandResp getCommand(String deviceId, String commandId) {
        DeviceCommand command = deviceCommandRepository.selectByCommandId(commandId);
        if (command == null) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "指令不存在");
        }
        Device device = deviceIdentityResolver.requireByIdentity(deviceId, "设备不存在");
        String globalDeviceId = deviceIdentityResolver.resolveGlobalDeviceId(device);
        boolean belongs = (StringUtils.hasText(globalDeviceId) && globalDeviceId.equals(command.getDeviceId()))
                || (StringUtils.hasText(deviceId) && deviceId.equals(command.getDeviceId()));
        if (!belongs) {
            throw new BusinessException(ResultCode.FORBIDDEN, "指令不属于该设备");
        }
        return toResp(command);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int markTimeouts(long timeoutMs) {
        LocalDateTime deadline = LocalDateTime.now().minus(timeoutMs, ChronoUnit.MILLIS);
        int affected = deviceCommandRepository.markTimeoutBefore(deadline);
        if (affected > 0) {
            increment(METRIC_TIMEOUT, affected);
            log.warn("Marked {} device commands as TIMEOUT, deadline={}", affected, deadline);
        }
        return affected;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean markDispatched(String commandId, String messageId) {
        // Implements [T1]：MQTT 桥接下行成功后回填 message_id（commandId 为幂等键，唯一命中条件）
        if (!StringUtils.hasText(commandId) || !StringUtils.hasText(messageId)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "commandId 与 messageId 不能为空");
        }
        int affected = deviceCommandRepository.updateMessageIdByCommandId(commandId, messageId);
        if (affected <= 0) {
            log.warn("Mark dispatched ignored, unknown command, commandId={}", commandId);
            return false;
        }
        log.info("Command messageId backfilled, commandId={}, messageId={}", commandId, messageId);
        return true;
    }

    private String newCommandId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private DeviceCommand buildCommand(String commandId,
                                       String deviceId,
                                       String productKey,
                                       String deviceName,
                                       String commandName,
                                       Map<String, Object> params,
                                       String source,
                                       String traceId) {
        LocalDateTime now = LocalDateTime.now();
        DeviceCommand command = new DeviceCommand();
        command.setId(IdWorker.getIdStr());
        command.setCommandId(commandId);
        command.setDeviceId(deviceId);
        command.setProductKey(productKey);
        command.setDeviceName(deviceName);
        command.setCommandName(commandName);
        command.setParamsJson(writeJson(params));
        command.setStatus(STATUS_SENT);
        command.setSource(source);
        command.setTraceId(traceId);
        command.setCreatedAt(now);
        command.setUpdatedAt(now);
        command.setIsDeleted(0);
        return command;
    }

    private void publishCommandDispatch(DeviceCommand command, Map<String, Object> params) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("commandId", command.getCommandId());
        payload.put("deviceId", command.getDeviceId());
        payload.put("productKey", command.getProductKey());
        payload.put("deviceName", command.getDeviceName());
        payload.put("commandName", command.getCommandName());
        payload.put("params", params);
        payload.put("status", command.getStatus());

        DeviceEvent event = DeviceEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .eventType(DeviceEventType.COMMAND_DISPATCH)
                .deviceId(command.getDeviceId())
                .timestamp(System.currentTimeMillis())
                .source("aiot-device-service")
                .traceId(command.getTraceId())
                .version(1L)
                .payload(payload)
                .build();
        try {
            String body = objectMapper.writeValueAsString(event);
            Map<String, String> fields = new HashMap<>();
            fields.put("eventId", event.getEventId());
            fields.put("eventType", event.getEventType().name());
            fields.put("deviceId", command.getDeviceId());
            fields.put("payload", body);
            redisUtils.addToStream(deviceEventStream, fields);
        } catch (JsonProcessingException ex) {
            log.warn("Failed to publish COMMAND_DISPATCH event, commandId={}", command.getCommandId(), ex);
        }
    }

    private String resolveTraceId(String explicit) {
        return StringUtils.hasText(explicit) ? explicit : MDC.get("traceId");
    }

    private Map<String, Object> toParamMap(Object value) {
        if (value == null) {
            return new HashMap<>();
        }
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

    private String writeJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            return null;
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

    private DeviceCommandResp toResp(DeviceCommand command) {
        DeviceCommandResp resp = new DeviceCommandResp();
        resp.setCommandId(command.getCommandId());
        resp.setDeviceId(command.getDeviceId());
        resp.setProductKey(command.getProductKey());
        resp.setDeviceName(command.getDeviceName());
        resp.setCommandName(command.getCommandName());
        resp.setParams(readJson(command.getParamsJson()));
        resp.setStatus(command.getStatus());
        resp.setMessageId(command.getMessageId());
        resp.setErrorMessage(command.getErrorMessage());
        resp.setSource(command.getSource());
        resp.setTraceId(command.getTraceId());
        resp.setCreatedAt(command.getCreatedAt());
        resp.setUpdatedAt(command.getUpdatedAt());
        resp.setAckedAt(command.getAckedAt());
        return resp;
    }

    private void increment(String metricName) {
        increment(metricName, 1.0);
    }

    private void increment(String metricName, double amount) {
        if (meterRegistry == null) {
            return;
        }
        Counter.builder(metricName).register(meterRegistry).increment(amount);
    }

    /**
     * Implements [T3/GAP-04]：按设备身份回查 tenant_id 并上报「首条命令闭环」。
     *
     * <p>异步指令回执线程无租户上下文，故按 deviceId 回查租户。埋点 best-effort：
     * 依赖缺失或异常一律降级为日志，绝不阻断指令闭环主链路（可关停）。</p>
     */
    private void reportCommandLoopClosedSafely(String globalDeviceId) {
        if (tenantActivationService == null || deviceRepository == null || !StringUtils.hasText(globalDeviceId)) {
            return;
        }
        try {
            String tenantId = deviceRepository.selectTenantIdByIdentity(globalDeviceId);
            tenantActivationService.markCommandLoopClosed(tenantId);
        } catch (Exception ex) {
            log.warn("Tenant activation instrumentation failed for command loop closed, deviceId={}",
                    globalDeviceId, ex);
        }
    }
}

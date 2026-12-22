package com.aiot.mqtt.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Implements [T1] 指令下行 payload，字段对齐 edge/contracts/device_command.schema.json。
 *
 * <p>required: commandId / deviceId / commandName / status；
 * productKey、deviceName 用于拼接 MQTT 下行 topic；messageId 为 MQTT/EMQX 侧下行消息 ID。</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CommandDispatchMessage {

    private String commandId;

    private String deviceId;

    private String productKey;

    private String deviceName;

    private String commandName;

    private Map<String, Object> params;

    /** PENDING / SENT / ACKED / FAILED / TIMEOUT */
    private String status;

    private String messageId;

    private String traceId;

    private Long createdAt;
}

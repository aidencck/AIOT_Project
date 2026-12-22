package com.aiot.device.service;

import com.aiot.common.event.DeviceEvent;
import com.aiot.device.dto.CommandReq;
import com.aiot.device.dto.CommandResp;
import com.aiot.device.dto.DeviceCommandResp;

/**
 * Implements [D1/W2.2] 设备指令下发闭环服务：desired -&gt; downlink -&gt; ack -&gt; 影子收敛。
 */
public interface DeviceCommandService {

    /**
     * 提交显式控制指令：校验设备存在，生成 commandId 落库（SENT/DIRECT），并发布 COMMAND_DISPATCH 下行事件。
     */
    CommandResp submitCommand(String deviceId, CommandReq req);

    /**
     * 处理影子 desired 变更产生的下行指令事件（SHADOW_COMMAND_DISPATCH）：
     * 落库 device_command（SENT/SHADOW）并发布 COMMAND_DISPATCH 事件。
     */
    void handleShadowDispatch(DeviceEvent event);

    /**
     * 处理设备指令回执事件（COMMAND_ACK）：更新指令状态为 ACKED/FAILED，并回写影子 reported 使 delta 收敛。
     */
    void handleAck(DeviceEvent event);

    /**
     * 查询指定设备下的指令详情（校验设备归属）。
     */
    DeviceCommandResp getCommand(String deviceId, String commandId);

    /**
     * 将超时（PENDING/SENT 且 created_at 早于 now - timeoutMs）的指令置为 TIMEOUT。
     *
     * @return 被标记为 TIMEOUT 的指令数量
     */
    int markTimeouts(long timeoutMs);

    /**
     * Implements [T1]：MQTT 下行桥接成功后回填 device_command.message_id（MQTT/EMQX 侧下行消息 ID）。
     *
     * @param commandId 指令幂等键（唯一命中条件）
     * @param messageId 下行消息 ID
     * @return 命中并更新返回 true；指令不存在返回 false
     */
    boolean markDispatched(String commandId, String messageId);
}

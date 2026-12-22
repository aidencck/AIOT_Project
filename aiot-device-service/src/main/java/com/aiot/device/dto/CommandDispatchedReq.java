package com.aiot.device.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Implements [T1]：MQTT 下游桥接成功后回填 message_id 的内部请求体。
 */
@Data
public class CommandDispatchedReq {

    /**
     * 下行消息 ID（MQTT/EMQX 侧）
     */
    @NotBlank(message = "messageId 不能为空")
    private String messageId;
}

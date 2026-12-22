package com.aiot.device.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Implements [D1/W2.2] 设备指令详情响应。
 */
@Data
public class DeviceCommandResp {

    @Schema(description = "指令 ID")
    private String commandId;

    @Schema(description = "目标设备全局 ID")
    private String deviceId;

    @Schema(description = "产品 Key")
    private String productKey;

    @Schema(description = "设备名")
    private String deviceName;

    @Schema(description = "指令名称")
    private String commandName;

    @Schema(description = "指令参数")
    private Map<String, Object> params;

    @Schema(description = "指令状态 PENDING/SENT/ACKED/FAILED/TIMEOUT")
    private String status;

    @Schema(description = "下行消息 ID")
    private String messageId;

    @Schema(description = "失败原因")
    private String errorMessage;

    @Schema(description = "指令来源 SHADOW/DIRECT")
    private String source;

    @Schema(description = "链路追踪 ID")
    private String traceId;

    @Schema(description = "下发时间")
    private LocalDateTime createdAt;

    @Schema(description = "更新时间")
    private LocalDateTime updatedAt;

    @Schema(description = "回执时间")
    private LocalDateTime ackedAt;
}

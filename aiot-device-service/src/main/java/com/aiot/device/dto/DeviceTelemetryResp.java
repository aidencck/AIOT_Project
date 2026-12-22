package com.aiot.device.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Implements [D5/W2.3] 设备遥测响应。
 */
@Data
public class DeviceTelemetryResp {

    @Schema(description = "遥测事件幂等键")
    private String eventId;

    @Schema(description = "设备全局 ID")
    private String deviceId;

    @Schema(description = "产品 Key")
    private String productKey;

    @Schema(description = "设备名")
    private String deviceName;

    @Schema(description = "物模型属性快照")
    private Map<String, Object> properties;

    @Schema(description = "上报时间")
    private LocalDateTime eventTime;

    @Schema(description = "链路追踪 ID")
    private String traceId;
}

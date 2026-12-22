package com.aiot.device.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Implements [D5/W2.3] 遥测持久化：物模型属性上报时序实体。
 *
 * <p>承载 TELEMETRY_PROPERTY_REPORT 的落库快照，event_id 为幂等键（唯一索引）。</p>
 */
@Data
@TableName("device_telemetry")
public class DeviceTelemetry {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    /**
     * 遥测事件幂等键（唯一索引）
     */
    private String eventId;

    /**
     * 设备全局 ID
     */
    private String deviceId;

    private String productKey;

    private String deviceName;

    /**
     * 物模型属性快照 JSON
     */
    private String propertiesJson;

    /**
     * 上报时间（毫秒精度）
     */
    private LocalDateTime eventTime;

    private String traceId;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private Integer isDeleted;
}

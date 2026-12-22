package com.aiot.device.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Implements [D1/W2.2] 设备指令下发闭环实体。
 *
 * <p>承载 COMMAND_DISPATCH（下发）与 COMMAND_ACK（回执）的生命周期：
 * PENDING -&gt; SENT -&gt; ACKED / FAILED / TIMEOUT，commandId 为幂等键。</p>
 */
@Data
@TableName("device_command")
public class DeviceCommand {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    /**
     * 指令唯一 ID（幂等键，ack 通过它关联 downlink）
     */
    private String commandId;

    /**
     * 目标设备全局 ID
     */
    private String deviceId;

    private String productKey;

    private String deviceName;

    private String commandName;

    /**
     * 指令参数 JSON
     */
    private String paramsJson;

    /**
     * PENDING / SENT / ACKED / FAILED / TIMEOUT
     */
    private String status;

    private String messageId;

    private String errorMessage;

    /**
     * 指令来源：SHADOW（影子 desired 变更下发）/ DIRECT（显式控制指令）
     */
    private String source;

    private String traceId;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private LocalDateTime ackedAt;

    private Integer isDeleted;

    // Implements [BO-P0-2] 操作人审计
    @TableField(value = "create_by", fill = FieldFill.INSERT)
    private String createBy;

    @TableField(value = "update_by", fill = FieldFill.INSERT_UPDATE)
    private String updateBy;
}

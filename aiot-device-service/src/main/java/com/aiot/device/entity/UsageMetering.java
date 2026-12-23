package com.aiot.device.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 租户用量计量实体（Implements [T1]，GAP-01）。
 *
 * <p>对应 aiot_cloud 库 {@code usage_metering} 表（V1_1_21 建表）。为租户级用量计量事实源：
 * 按 (tenant_id, metric_key, meter_period) 唯一，累加式记录周期内用量。</p>
 *
 * <p>隔离：ADR-0004/0009——表进入 {@code aiot.tenant.ignore-tables}，按 tenant_id 显式过滤，
 * 不参与行级租户拦截（与 tenant_member 同策略）。</p>
 */
@Data
@TableName("usage_metering")
public class UsageMetering {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    private String tenantId;

    /** 计量维度键，如 device.online.count / ai.diagnosis.count。 */
    private String metricKey;

    /** 计量周期，如 2026-12（月）或 2026-12-23（日）。 */
    private String meterPeriod;

    /** 周期内累计用量。 */
    private Long quantity;

    /** 计量单位，如 count / kb / call。 */
    private String unit;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(fill = FieldFill.INSERT)
    private Integer isDeleted;
}

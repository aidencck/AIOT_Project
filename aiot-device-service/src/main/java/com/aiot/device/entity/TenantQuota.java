package com.aiot.device.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 租户配额实体（Implements [T1]，配合 GAP-01/02）。
 *
 * <p>对应 aiot_cloud 库 {@code tenant_quota} 表（V1_1_21 建表）。按
 * (tenant_id, quota_key, period) 唯一，记录周期内配额上限与已用量，供超配拦截。</p>
 *
 * <p>隔离：ADR-0004/0009——表进入 {@code aiot.tenant.ignore-tables}，按 tenant_id 显式过滤。</p>
 */
@Data
@TableName("tenant_quota")
public class TenantQuota {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    private String tenantId;

    /** 配额维度键，建议与 metric_key 对齐。 */
    private String quotaKey;

    /** 周期内配额上限。 */
    private Long quotaLimit;

    /** 周期内已用量。 */
    private Long used;

    /** 配额周期，如 2026-12。 */
    private String period;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(fill = FieldFill.INSERT)
    private Integer isDeleted;
}

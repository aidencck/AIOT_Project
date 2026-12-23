package com.aiot.device.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 租户订阅/套餐实体（Implements [T1]，GAP-02）。
 *
 * <p>对应 aiot_cloud 库 {@code tenant_plan} 表（V1_1_21 建表）。为租户订阅事实源：
 * 按 (tenant_id, plan_code) 唯一，记录套餐生效区间与状态。</p>
 *
 * <p>隔离：ADR-0004/0009——表进入 {@code aiot.tenant.ignore-tables}，按 tenant_id 显式过滤。</p>
 */
@Data
@TableName("tenant_plan")
public class TenantPlan {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    private String tenantId;

    /** 套餐编码，如 free / pro / enterprise。 */
    private String planCode;

    /** 套餐名称。 */
    private String planName;

    /** 状态 1-生效 0-停用。 */
    private Integer status;

    private LocalDateTime effectiveFrom;

    private LocalDateTime effectiveTo;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(fill = FieldFill.INSERT)
    private Integer isDeleted;
}

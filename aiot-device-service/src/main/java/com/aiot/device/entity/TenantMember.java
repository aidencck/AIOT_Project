package com.aiot.device.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 租户成员实体（Implements [T3/P2]）。
 *
 * <p>对应 aiot_cloud 库 {@code tenant_member} 表（V1_1_16 建表）。{@code tenant_member} 为
 * 平台级跨租户映射表，不参与租户行级拦截（需在各服务 {@code aiot.tenant.ignore-tables} 显式忽略），
 * 查询按 {@code tenant_id} 显式过滤。</p>
 */
@Data
@TableName("tenant_member")
public class TenantMember {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    private String tenantId;

    private String userId;

    /** 租户角色 1-OWNER 2-ADMIN 3-MEMBER（见 {@link com.aiot.device.model.TenantRole}）。 */
    private Integer role;

    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(fill = FieldFill.INSERT)
    private Integer isDeleted;

    // Implements [BO-P0-2] 操作人审计
    @TableField(value = "create_by", fill = FieldFill.INSERT)
    private String createBy;

    @TableField(value = "update_by", fill = FieldFill.INSERT_UPDATE)
    private String updateBy;
}

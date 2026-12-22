package com.aiot.device.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 设备凭证表
 */
@Data
@TableName("device_credential")
public class DeviceCredential {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    private String deviceId;

    /**
     * 认证类型：1-一机一密，2-一型一密
     */
    private Integer authType;

    /**
     * 设备密钥：开启落库保护（AC-4.2）时为 {@code enc:v1:} 前缀的 AES-256-GCM 密文，历史行为明文。
     */
    private String deviceSecret;

    /**
     * 设备密钥 SHA-256 指纹（Implements [AC-4.2]），用于完整性/审计比对，不可逆。
     */
    private String deviceSecretHash;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(fill = FieldFill.INSERT)
    private Integer isDeleted;

    // Implements [BO-P0-2] 操作人审计
    @TableField(value = "create_by", fill = FieldFill.INSERT)
    private String createBy;

    @TableField(value = "update_by", fill = FieldFill.INSERT_UPDATE)
    private String updateBy;
}

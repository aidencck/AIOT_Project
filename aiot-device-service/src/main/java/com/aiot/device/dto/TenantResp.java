package com.aiot.device.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 租户信息响应（Implements [T3/P2]）。
 */
@Data
public class TenantResp {

    @Schema(description = "租户ID")
    private String id;

    @Schema(description = "租户名称")
    private String name;

    @Schema(description = "状态 1-启用 0-停用")
    private Integer status;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}

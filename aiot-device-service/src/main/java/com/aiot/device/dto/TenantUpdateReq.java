package com.aiot.device.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 更新租户请求（Implements [T3/P2]）；字段可空，仅更新非空字段。
 */
@Data
public class TenantUpdateReq {

    @Schema(description = "租户名称", example = "ACME 科技")
    @Size(max = 128, message = "name 长度不能超过128")
    private String name;

    @Schema(description = "状态 1-启用 0-停用", example = "1")
    @Min(value = 0, message = "status 取值 0 或 1")
    @Max(value = 1, message = "status 取值 0 或 1")
    private Integer status;
}

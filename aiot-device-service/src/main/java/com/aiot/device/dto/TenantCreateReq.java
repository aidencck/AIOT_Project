package com.aiot.device.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 创建租户请求（Implements [T3/P2]）。
 */
@Data
public class TenantCreateReq {

    @Schema(description = "租户名称", example = "ACME 科技")
    @NotBlank(message = "name 不能为空")
    @Size(max = 128, message = "name 长度不能超过128")
    private String name;
}

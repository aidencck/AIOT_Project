package com.aiot.device.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 新增租户成员请求（Implements [T3/P2]）。
 */
@Data
public class TenantMemberAddReq {

    @Schema(description = "用户ID", example = "100001")
    @NotBlank(message = "userId 不能为空")
    private String userId;

    @Schema(description = "租户角色 1-OWNER 2-ADMIN 3-MEMBER，缺省 3", example = "3")
    private Integer role;
}

package com.aiot.device.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 修改租户成员角色请求（Implements [T3/P2]）。
 */
@Data
public class TenantMemberRoleUpdateReq {

    @Schema(description = "租户角色 1-OWNER 2-ADMIN 3-MEMBER", example = "2")
    @NotNull(message = "role 不能为空")
    private Integer role;
}

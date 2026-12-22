package com.aiot.device.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 租户成员响应（Implements [T3/P2]）。
 */
@Data
public class TenantMemberResp {

    @Schema(description = "成员记录ID")
    private String id;

    @Schema(description = "租户ID")
    private String tenantId;

    @Schema(description = "用户ID")
    private String userId;

    @Schema(description = "租户角色 1-OWNER 2-ADMIN 3-MEMBER")
    private Integer role;

    @Schema(description = "角色名称")
    private String roleName;
}

package com.aiot.device.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 租户切换响应（Implements [T3/P2]）：返回携带目标租户的新访问令牌。
 */
@Data
public class TenantSwitchResp {

    @Schema(description = "切换后的租户ID")
    private String tenantId;

    @Schema(description = "携带新租户 tenant_id 的访问令牌")
    private String token;
}

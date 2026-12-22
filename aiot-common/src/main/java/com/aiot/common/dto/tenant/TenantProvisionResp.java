package com.aiot.common.dto.tenant;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 租户开通响应（Implements [T3/P2]，跨服务共享）。
 */
@Data
public class TenantProvisionResp {

    @Schema(description = "开通后用户所属租户ID")
    private String tenantId;
}

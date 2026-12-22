package com.aiot.common.dto.tenant;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 租户开通请求（Implements [T3/P2]，跨服务共享）。
 *
 * <p>供 home-service 注册流程经内部接口调用 device-service：{@code tenantId} 非空表示加入
 * 已有租户（会员），为空表示新建个人租户（所有者）。</p>
 */
@Data
public class TenantProvisionReq {

    @Schema(description = "用户ID", example = "100001")
    private String userId;

    @Schema(description = "昵称（用于个人租户命名）", example = "张三")
    private String nickname;

    @Schema(description = "目标租户ID（非空=加入该租户，为空=新建个人租户）")
    private String tenantId;
}

package com.aiot.device.controller;

import com.aiot.common.api.Result;
import com.aiot.common.dto.tenant.TenantProvisionReq;
import com.aiot.common.dto.tenant.TenantProvisionResp;
import com.aiot.device.service.TenantService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户域内部接口（Implements [T3/P2]，仅服务间调用）。
 *
 * <p>供 home-service 注册流程调用：校验/创建租户并写入成员关系，返回用户所属租户 ID，
 * 以消除注册默认硬编码 {@code 'platform'}。</p>
 */
@Hidden
@RestController
@RequestMapping("/api/v1/internal/tenants")
public class InternalTenantController {

    private final TenantService tenantService;

    public InternalTenantController(TenantService tenantService) {
        this.tenantService = tenantService;
    }

    @PostMapping("/provision")
    public Result<TenantProvisionResp> provision(@Valid @RequestBody TenantProvisionReq req) {
        String tenantId = tenantService.provisionTenant(req);
        TenantProvisionResp resp = new TenantProvisionResp();
        resp.setTenantId(tenantId);
        return Result.success(resp);
    }
}

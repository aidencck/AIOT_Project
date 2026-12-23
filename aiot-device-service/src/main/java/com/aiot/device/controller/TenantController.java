package com.aiot.device.controller;

import com.aiot.common.security.RequirePlatformRole;
import com.aiot.device.annotation.RequireTenantRole;
import com.aiot.device.billing.BillView;
import com.aiot.device.dto.BillingResp;
import com.aiot.device.dto.TenantCreateReq;
import com.aiot.device.dto.TenantMemberAddReq;
import com.aiot.device.dto.TenantMemberResp;
import com.aiot.device.dto.TenantMemberRoleUpdateReq;
import com.aiot.device.dto.TenantResp;
import com.aiot.device.dto.TenantSwitchResp;
import com.aiot.device.dto.TenantUpdateReq;
import com.aiot.device.service.BillingService;
import com.aiot.device.service.TenantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import com.aiot.common.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 多租户管理面接口（Implements [T3/P2]）。
 *
 * <p>租户主数据 CRUD 受 {@link RequirePlatformRole} 保护（仅平台管理员）；租户成员管理与
 * 租户切换受 {@link RequireTenantRole} 保护（按租户内角色，数字越小权限越大）。</p>
 */
@Tag(name = "租户管理", description = "租户主数据、成员与角色、租户切换相关接口")
@RestController
@RequestMapping("/api/v1/tenants")
@Validated
@SecurityRequirement(name = OpenApiConfig.SECURITY_SCHEME_NAME)
public class TenantController {

    private final TenantService tenantService;
    private final BillingService billingService;

    public TenantController(TenantService tenantService, BillingService billingService) {
        this.tenantService = tenantService;
        this.billingService = billingService;
    }

    // ---- 租户 CRUD（平台管理员） ----

    @Operation(summary = "创建租户", description = "创建新租户，仅平台管理员")
    @ApiResponse(responseCode = "201", description = "创建成功")
    @ApiResponse(responseCode = "403", description = "非平台管理员")
    @RequirePlatformRole
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public String createTenant(@Valid @RequestBody TenantCreateReq req) {
        return tenantService.createTenant(req);
    }

    @Operation(summary = "查询租户列表", description = "查询全部租户，仅平台管理员")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "403", description = "非平台管理员")
    @RequirePlatformRole
    @GetMapping
    public List<TenantResp> listTenants() {
        return tenantService.listTenants();
    }

    @Operation(summary = "获取租户详情", description = "根据租户 ID 查询详情，仅平台管理员")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "404", description = "租户不存在")
    @RequirePlatformRole
    @GetMapping("/{tenantId}")
    public TenantResp getTenant(@Parameter(description = "租户 ID")
                                @PathVariable @NotBlank(message = "tenantId 不能为空") String tenantId) {
        return tenantService.getTenant(tenantId);
    }

    @Operation(summary = "更新租户", description = "更新租户名称/状态，仅平台管理员")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "404", description = "租户不存在")
    @RequirePlatformRole
    @PutMapping("/{tenantId}")
    public Void updateTenant(@Parameter(description = "租户 ID")
                             @PathVariable @NotBlank(message = "tenantId 不能为空") String tenantId,
                             @Valid @RequestBody TenantUpdateReq req) {
        tenantService.updateTenant(tenantId, req);
        return null;
    }

    @Operation(summary = "删除租户", description = "逻辑删除租户，仅平台管理员")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "404", description = "租户不存在")
    @RequirePlatformRole
    @DeleteMapping("/{tenantId}")
    public Void deleteTenant(@Parameter(description = "租户 ID")
                             @PathVariable @NotBlank(message = "tenantId 不能为空") String tenantId) {
        tenantService.deleteTenant(tenantId);
        return null;
    }

    // ---- 租户自助开通（登录态，无需平台角色） ----

    @Operation(summary = "租户自助开通", description = "登录用户自助创建租户并自动成为所有者（幂等）")
    @ApiResponse(responseCode = "201", description = "开通成功，返回租户 ID")
    @ApiResponse(responseCode = "401", description = "未登录")
    // Implements [T2] 自助开通：仅需 /api/** 默认登录态，不要求平台角色（既有平台 CRUD 鉴权不变）
    @PostMapping("/self-service")
    @ResponseStatus(HttpStatus.CREATED)
    public String selfServiceCreateTenant(@Valid @RequestBody TenantCreateReq req) {
        return tenantService.selfServiceCreateTenant(req);
    }

    // ---- 租户成员管理（租户内角色） ----

    @Operation(summary = "新增租户成员", description = "要求租户管理员(2)及以上")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "403", description = "租户权限不足")
    @RequireTenantRole(minRole = 2, denyMessage = "无权限管理该租户成员")
    @PostMapping("/{tenantId}/members")
    public Void addMember(@PathVariable @NotBlank(message = "tenantId 不能为空") String tenantId,
                          @Valid @RequestBody TenantMemberAddReq req) {
        tenantService.addMember(tenantId, req);
        return null;
    }

    @Operation(summary = "查询租户成员", description = "要求任意租户成员")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "403", description = "非租户成员")
    @RequireTenantRole(minRole = 3)
    @GetMapping("/{tenantId}/members")
    public List<TenantMemberResp> listMembers(@PathVariable @NotBlank(message = "tenantId 不能为空") String tenantId) {
        return tenantService.listMembers(tenantId);
    }

    @Operation(summary = "修改租户成员角色", description = "要求租户所有者(1)")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "403", description = "租户权限不足")
    @ApiResponse(responseCode = "404", description = "成员不存在")
    @RequireTenantRole(minRole = 1, denyMessage = "仅租户所有者可调整角色")
    @PutMapping("/{tenantId}/members/{userId}/role")
    public Void updateMemberRole(@PathVariable @NotBlank(message = "tenantId 不能为空") String tenantId,
                                 @PathVariable @NotBlank(message = "userId 不能为空") String userId,
                                 @Valid @RequestBody TenantMemberRoleUpdateReq req) {
        tenantService.updateMemberRole(tenantId, userId, req);
        return null;
    }

    @Operation(summary = "移除租户成员", description = "要求租户管理员(2)及以上")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "403", description = "租户权限不足")
    @ApiResponse(responseCode = "404", description = "成员不存在")
    @RequireTenantRole(minRole = 2, denyMessage = "无权限管理该租户成员")
    @DeleteMapping("/{tenantId}/members/{userId}")
    public Void removeMember(@PathVariable @NotBlank(message = "tenantId 不能为空") String tenantId,
                             @PathVariable @NotBlank(message = "userId 不能为空") String userId) {
        tenantService.removeMember(tenantId, userId);
        return null;
    }

    // ---- 租户切换 ----

    @Operation(summary = "切换当前租户", description = "校验成员身份后重新签发携带目标租户的令牌")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "403", description = "非租户成员")
    @RequireTenantRole(minRole = 3)
    @PostMapping("/{tenantId}/switch")
    public TenantSwitchResp switchTenant(@PathVariable @NotBlank(message = "tenantId 不能为空") String tenantId) {
        return tenantService.switchTenant(tenantId);
    }

    // ---- 计费账单（租户内角色） ----

    @Operation(summary = "查询租户账单", description = "按账期查询租户用量计价明细与合计，要求租户管理员(2)及以上")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "403", description = "租户权限不足")
    // Implements [T1] 计费定价与账单结算：强制鉴权（/api/** 默认鉴权 + 租户归属校验）
    @RequireTenantRole(minRole = 2, denyMessage = "无权限查看该租户账单")
    @GetMapping("/{tenantId}/billing")
    public BillingResp getBilling(@PathVariable @NotBlank(message = "tenantId 不能为空") String tenantId,
                                  @Parameter(description = "账期 YYYY-MM")
                                  @RequestParam("period") @NotBlank(message = "period 不能为空") String period) {
        return toBillingResp(billingService.computeBill(tenantId, period));
    }

    private BillingResp toBillingResp(BillView view) {
        BillingResp resp = new BillingResp();
        resp.setTenantId(view.getTenantId());
        resp.setPeriod(view.getPeriod());
        resp.setCurrency(view.getCurrency());
        resp.setTotalAmount(view.getTotalAmount());
        resp.setItems(view.getItems().stream().map(item -> {
            BillingResp.Item out = new BillingResp.Item();
            out.setMetricKey(item.getMetricKey());
            out.setQuantity(item.getQuantity());
            out.setUnitPrice(item.getUnitPrice());
            out.setAmount(item.getAmount());
            return out;
        }).toList());
        return resp;
    }
}

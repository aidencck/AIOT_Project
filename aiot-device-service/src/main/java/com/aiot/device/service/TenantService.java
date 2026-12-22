package com.aiot.device.service;

import com.aiot.common.dto.tenant.TenantProvisionReq;
import com.aiot.device.dto.TenantCreateReq;
import com.aiot.device.dto.TenantMemberAddReq;
import com.aiot.device.dto.TenantMemberResp;
import com.aiot.device.dto.TenantMemberRoleUpdateReq;
import com.aiot.device.dto.TenantResp;
import com.aiot.device.dto.TenantSwitchResp;
import com.aiot.device.dto.TenantUpdateReq;

import java.util.List;

/**
 * 多租户管理面服务（Implements [T3/P2]）。
 *
 * <p>承载租户主数据 CRUD、租户成员/角色管理、租户切换与注册开通。租户主数据（tenant）
 * 与成员映射（tenant_member）均位于 aiot_cloud 库，由本服务直访。</p>
 */
public interface TenantService {

    /** 创建租户（平台管理员），返回租户 ID。 */
    String createTenant(TenantCreateReq req);

    /** 列出全部租户（平台管理员）。 */
    List<TenantResp> listTenants();

    /** 查询租户详情；不存在抛 404。 */
    TenantResp getTenant(String tenantId);

    /** 更新租户名称/状态；不存在抛 404。 */
    void updateTenant(String tenantId, TenantUpdateReq req);

    /** 删除租户（逻辑删除）；不存在抛 404。 */
    void deleteTenant(String tenantId);

    /** 新增租户成员；租户不存在抛 404，成员重复抛 400。 */
    void addMember(String tenantId, TenantMemberAddReq req);

    /** 列出租户成员。 */
    List<TenantMemberResp> listMembers(String tenantId);

    /** 移除租户成员；非成员抛 404。 */
    void removeMember(String tenantId, String userId);

    /** 修改租户成员角色；非成员抛 404。 */
    void updateMemberRole(String tenantId, String userId, TenantMemberRoleUpdateReq req);

    /** 切换当前用户租户上下文：校验成员身份后重新签发携带目标租户的令牌。 */
    TenantSwitchResp switchTenant(String tenantId);

    /** 注册开通：加入已有租户（会员）或新建个人租户（所有者），返回用户所属租户 ID。 */
    String provisionTenant(TenantProvisionReq req);
}

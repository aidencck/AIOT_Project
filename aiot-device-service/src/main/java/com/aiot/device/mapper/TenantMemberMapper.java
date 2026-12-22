package com.aiot.device.mapper;

import com.aiot.device.entity.TenantMember;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface TenantMemberMapper extends BaseMapper<TenantMember> {

    /**
     * Implements [T3/P2] 按 (tenantId, userId) 查询租户角色，供 {@code @RequireTenantRole} 与租户切换鉴权。
     *
     * <p>{@code tenant_member} 为平台级映射表（租户拦截器忽略），此处按 {@code tenant_id} 显式过滤。</p>
     *
     * @return 角色编码（1/2/3）；非成员返回 {@code null}
     */
    @Select("SELECT role FROM tenant_member WHERE tenant_id = #{tenantId} AND user_id = #{userId} AND is_deleted = 0 LIMIT 1")
    Integer selectRole(@Param("tenantId") String tenantId, @Param("userId") String userId);
}

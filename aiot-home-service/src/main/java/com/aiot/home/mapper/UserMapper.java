package com.aiot.home.mapper;

import com.aiot.home.entity.User;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * User Mapper
 */
@Mapper
public interface UserMapper extends BaseMapper<User> {

    /**
     * Implements [D4/W2.4] 登录入口解析用户所属租户。
     *
     * <p>登录为无租户上下文的公开入口，无法从 {@code TenantContext} 推断租户；此处按手机号
     * 直读用户自身 {@code tenant_id}（实体不新增字段，符合 ADR-0004）。无上下文时租户拦截器旁路，
     * 本查询原样执行。</p>
     */
    @Select("SELECT tenant_id FROM user_info WHERE phone = #{phone} AND is_deleted = 0 LIMIT 1")
    String selectTenantIdByPhone(@Param("phone") String phone);
}

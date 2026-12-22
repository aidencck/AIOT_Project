package com.aiot.home.mapper;

import com.aiot.home.entity.User;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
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

    /**
     * Implements [T3/P2] 注册写入真实 tenant_id。
     *
     * <p>注册为无租户上下文的公开入口，租户拦截器旁路，无法由拦截器注入 tenant_id；
     * 此处显式写入真实租户（个人租户或加入的租户），消除 DB 默认硬编码 {@code 'platform'}。
     * 与 {@link #selectTenantIdByPhone(String)} 同源风格（显式列 + 逻辑删除位）。</p>
     */
    @Insert("INSERT INTO user_info (id, tenant_id, global_user_id, phone, password, nickname, is_deleted, create_time, update_time) "
            + "VALUES (#{id}, #{tenantId}, #{globalUserId}, #{phone}, #{password}, #{nickname}, 0, NOW(), NOW())")
    int insertWithTenant(@Param("id") String id,
                         @Param("tenantId") String tenantId,
                         @Param("globalUserId") String globalUserId,
                         @Param("phone") String phone,
                         @Param("password") String password,
                         @Param("nickname") String nickname);
}

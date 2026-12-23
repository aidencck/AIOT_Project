package com.aiot.home.mapper;

import com.aiot.home.entity.User;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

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

    /**
     * Implements [P0-D] DSAR 删除闭环：数据主体删除请求——原子「匿名化 PII + 标记逻辑删除」。
     *
     * <p>软删口径对齐 {@code .cursorrules}「手写 {@code is_deleted} 条件，禁 {@code @TableLogic}」：
     * 显式置 {@code is_deleted = 1}（保留行用于审计，可观测/可追溯），同时覆写
     * {@code phone/password/nickname} 三项 PII，使原始个人数据不可逆恢复。
     * 归属二次校验：{@code WHERE id = #{id} AND tenant_id = #{tenantId} AND is_deleted = 0}
     * 保证仅作用于「当前请求租户下的目标用户行」（resourceId + tenantId 双条件）。
     * {@code create_by/create_time} 保持不动（审计留痕），{@code update_by} 记操作主体。</p>
     *
     * @return 受影响行数；0 表示目标用户不存在/已被删除/租户不匹配（越权）
     */
    @Update("UPDATE user_info SET phone = #{anonPhone}, password = #{anonPassword}, nickname = #{nickname}, "
            + "is_deleted = 1, update_by = #{operator} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND is_deleted = 0")
    int anonymizeUser(@Param("id") String id,
                      @Param("tenantId") String tenantId,
                      @Param("anonPhone") String anonPhone,
                      @Param("anonPassword") String anonPassword,
                      @Param("nickname") String nickname,
                      @Param("operator") String operator);
}

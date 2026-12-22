-- =============================================================================
-- Implements [T3/P2] 多租户管理面：租户成员表（tenant_member）
--
-- 依据 ADR-0004《多租户隔离模型》，在补齐全库 tenant_id 之后，补齐「经营操作面」：
--   租户主数据（tenant，V1_1_13 已建）需要成员与角色才能承载成员管理 / 租户切换 / 角色鉴权。
--
-- 设计：
--   * 归属 aiot_cloud 库 —— 与 tenant 主数据同库，保证「租户 + 成员」聚合在同一事务域内（不变式 I1：单一信源）。
--   * 列 (tenant_id, user_id, role)：role 为租户级角色编码，1-OWNER 2-ADMIN 3-MEMBER
--     （与家庭角色约定一致：数字越小权限越大），与 com.aiot.device.model.TenantRole 对齐。
--   * 该表为「平台级」映射表，跨租户语义——不参与 MyBatis-Plus 租户行级拦截
--     （由各服务 aiot.tenant.ignore-tables 显式忽略，与 tenant 主数据同策略），查询按 tenant_id 显式过滤。
--   * 无物理外键（与 V1_1_13 风格一致）；成员移除用物理删除，避免软删除与唯一约束冲突。
--
-- 幂等性说明：Flyway 版本化迁移，由 flyway_schema_history_aiot_cloud 保证一次性顺序 apply。
--   回滚：DROP TABLE tenant_member。
-- =============================================================================

CREATE TABLE IF NOT EXISTS `tenant_member` (
  `id` varchar(32) NOT NULL COMMENT '主键',
  `tenant_id` varchar(32) NOT NULL COMMENT '租户ID',
  `user_id` varchar(64) NOT NULL COMMENT '用户ID',
  `role` tinyint NOT NULL DEFAULT 3 COMMENT '租户角色 1-OWNER 2-ADMIN 3-MEMBER',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除',
  PRIMARY KEY (`id`),
  KEY `idx_tenant_member_tenant_user` (`tenant_id`, `user_id`),
  KEY `idx_tenant_member_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='租户成员';

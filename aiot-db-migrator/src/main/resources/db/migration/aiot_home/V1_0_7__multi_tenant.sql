-- =============================================================================
-- Implements [D4/W2.4] 多租户隔离：全表 tenant_id 列（一次性强约束）
--
-- 依据 ADR-0004《多租户隔离模型》，为 aiot_home 全部业务表逐表加
-- tenant_id varchar(32) NOT NULL DEFAULT 'platform' + 索引 idx_<表名>_tenant，
-- 供 MyBatis-Plus TenantLineInnerInterceptor 在 SQL 层强制追加 tenant_id = <current>
-- （无租户上下文时旁路，后台/系统路径保持现状）。
--
-- 覆盖表清单（5 张，来自 baseline 及后续迁移的全部 CREATE TABLE，一一对应、无遗漏）：
--   user_info, home_info, room_info, home_member, home_delete_compensation_task
--
-- 说明：aiot_home 库**只加列不建表** —— tenant 主数据统一在 aiot_cloud 库（V1_1_13），
--   本库不重复维护租户主数据，避免第二口径（不变式 I1：同一口径单一信源）。
--
-- 排除表及理由：
--   * flyway_schema_history_aiot_home —— Flyway 迁移元数据表（非业务表，由 Flyway 自建）。
--
-- 幂等性说明：本迁移是 Flyway 版本化迁移，由 flyway_schema_history_aiot_home 保证
--   「一次性顺序 apply」，不会被重复执行，故直写 ALTER TABLE ... ADD COLUMN，不引入
--   存储过程（与 V1_0_1 / V1_0_3 / V1_0_5 既有风格一致）。
--   回滚：DROP COLUMN tenant_id（见 ADR-0004 回滚策略）。
--   默认值 'platform' 与 com.aiot.common.tenant.TenantContext.DEFAULT_TENANT 对齐；无外键。
-- =============================================================================

ALTER TABLE `user_info`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_user_info_tenant` (`tenant_id`);

ALTER TABLE `home_info`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_home_info_tenant` (`tenant_id`);

ALTER TABLE `room_info`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_room_info_tenant` (`tenant_id`);

ALTER TABLE `home_member`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_home_member_tenant` (`tenant_id`);

ALTER TABLE `home_delete_compensation_task`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_home_delete_compensation_task_tenant` (`tenant_id`);

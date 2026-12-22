-- =============================================================================
-- Implements [D4/W2.4] 多租户隔离：tenant 主数据表 + 全表 tenant_id 列（一次性强约束）
--
-- 依据 ADR-0004《多租户隔离模型》，把 tenant 提升为一等隔离维度：
--   1) 新增 tenant 主数据表（幂等 CREATE TABLE IF NOT EXISTS）；
--   2) 为 aiot_cloud 全部业务表逐表加 tenant_id varchar(32) NOT NULL DEFAULT 'platform'
--      + 索引 idx_<表名>_tenant，供 MyBatis-Plus TenantLineInnerInterceptor 在 SQL 层
--      强制追加 tenant_id = <current>（无租户上下文时旁路，后台/系统路径保持现状）。
--
-- 覆盖表清单（13 张，来自 baseline 及后续迁移的全部 CREATE TABLE，一一对应、无遗漏）：
--   product_info, device_info, device_credential, firmware_package,
--   ota_upgrade_task, ota_upgrade_record,
--   ai_diagnosis_record, ai_feedback_record, ai_case_library,
--   ai_mysql_write_outbox, ai_case_materialization_task,
--   device_command, device_telemetry
--
-- 排除表及理由：
--   * tenant                              —— 本次新建的租户主数据表本身，无 tenant_id 归属语义；
--   * flyway_schema_history_aiot_cloud    —— Flyway 迁移元数据表（非业务表，由 Flyway 自建）。
--
-- 幂等性说明：本迁移是 Flyway 版本化迁移，由 flyway_schema_history_aiot_cloud 保证
--   「一次性顺序 apply」，不会被重复执行，故直写 ALTER TABLE ... ADD COLUMN，不引入
--   存储过程（与 V1_1_3 / V1_1_4 / V1_1_9 / V1_1_11 既有风格一致）。
--   回滚：DROP TABLE tenant / DROP COLUMN tenant_id（见 ADR-0004 回滚策略）。
--   默认值 'platform' 与 com.aiot.common.tenant.TenantContext.DEFAULT_TENANT 对齐；无外键。
-- =============================================================================

-- 1. 租户主数据表
CREATE TABLE IF NOT EXISTS `tenant` (
  `id` varchar(32) NOT NULL COMMENT '租户ID',
  `name` varchar(128) NOT NULL COMMENT '租户名称',
  `status` tinyint NOT NULL DEFAULT 1 COMMENT '状态 1-启用 0-停用',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除',
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='租户主数据';

-- 2. 全业务表补 tenant_id 列 + 索引（逐表覆盖，见文件头清单）
ALTER TABLE `product_info`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_product_info_tenant` (`tenant_id`);

ALTER TABLE `device_info`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_device_info_tenant` (`tenant_id`);

ALTER TABLE `device_credential`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_device_credential_tenant` (`tenant_id`);

ALTER TABLE `firmware_package`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_firmware_package_tenant` (`tenant_id`);

ALTER TABLE `ota_upgrade_task`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_ota_upgrade_task_tenant` (`tenant_id`);

ALTER TABLE `ota_upgrade_record`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_ota_upgrade_record_tenant` (`tenant_id`);

ALTER TABLE `ai_diagnosis_record`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_ai_diagnosis_record_tenant` (`tenant_id`);

ALTER TABLE `ai_feedback_record`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_ai_feedback_record_tenant` (`tenant_id`);

ALTER TABLE `ai_case_library`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_ai_case_library_tenant` (`tenant_id`);

ALTER TABLE `ai_mysql_write_outbox`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_ai_mysql_write_outbox_tenant` (`tenant_id`);

ALTER TABLE `ai_case_materialization_task`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_ai_case_materialization_task_tenant` (`tenant_id`);

ALTER TABLE `device_command`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_device_command_tenant` (`tenant_id`);

ALTER TABLE `device_telemetry`
    ADD COLUMN `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID' AFTER `id`,
    ADD KEY `idx_device_telemetry_tenant` (`tenant_id`);

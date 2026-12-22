-- =============================================================================
-- Implements [BO-P0-2] 操作人审计列：create_by / update_by
-- 依据 docs/adr/0013-ops-persistence-and-operator-audit.md
--
-- 现状：业务写表无操作人列，无法追溯「谁创建/修改」。由 MyMetaObjectHandler
--       从 RequestUserContext 自动填充（无上下文写 'system'）。
--
-- 覆盖：aiot_cloud 管理面写表（遥测 device_telemetry 为机器数据，不纳入）。
-- 幂等：Flyway 版本化迁移，一次性 apply。回滚：DROP COLUMN create_by, update_by。
-- =============================================================================

ALTER TABLE `product_info`      ADD COLUMN `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)' AFTER `update_time`,
                                ADD COLUMN `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)' AFTER `create_by`;

ALTER TABLE `device_info`       ADD COLUMN `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)' AFTER `update_time`,
                                ADD COLUMN `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)' AFTER `create_by`;

ALTER TABLE `device_credential` ADD COLUMN `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)' AFTER `update_time`,
                                ADD COLUMN `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)' AFTER `create_by`;

ALTER TABLE `firmware_package`  ADD COLUMN `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)' AFTER `update_time`,
                                ADD COLUMN `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)' AFTER `create_by`;

ALTER TABLE `ota_upgrade_task`  ADD COLUMN `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)' AFTER `update_time`,
                                ADD COLUMN `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)' AFTER `create_by`;

ALTER TABLE `ota_upgrade_record` ADD COLUMN `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)' AFTER `update_time`,
                                ADD COLUMN `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)' AFTER `create_by`;

ALTER TABLE `device_command`    ADD COLUMN `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)' AFTER `update_time`,
                                ADD COLUMN `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)' AFTER `create_by`;

ALTER TABLE `tenant`            ADD COLUMN `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)' AFTER `updated_at`,
                                ADD COLUMN `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)' AFTER `create_by`;

ALTER TABLE `tenant_member`     ADD COLUMN `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)' AFTER `updated_at`,
                                ADD COLUMN `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)' AFTER `create_by`;

-- =============================================================================
-- Implements [BO-P0-2] 操作人审计列：create_by / update_by（aiot_home）
-- 依据 docs/adr/0013-ops-persistence-and-operator-audit.md
--
-- 现状：home 域写表无操作人列；由 MyMetaObjectHandler 从 RequestUserContext 自动填充。
-- 幂等：Flyway 版本化迁移，一次性 apply。回滚：DROP COLUMN create_by, update_by。
-- =============================================================================

ALTER TABLE `user_info`                      ADD COLUMN `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)' AFTER `update_time`,
                                             ADD COLUMN `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)' AFTER `create_by`;

ALTER TABLE `home_info`                      ADD COLUMN `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)' AFTER `update_time`,
                                             ADD COLUMN `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)' AFTER `create_by`;

ALTER TABLE `room_info`                      ADD COLUMN `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)' AFTER `update_time`,
                                             ADD COLUMN `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)' AFTER `create_by`;

ALTER TABLE `home_member`                    ADD COLUMN `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)' AFTER `update_time`,
                                             ADD COLUMN `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)' AFTER `create_by`;

ALTER TABLE `home_delete_compensation_task`  ADD COLUMN `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)' AFTER `update_time`,
                                             ADD COLUMN `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)' AFTER `create_by`;

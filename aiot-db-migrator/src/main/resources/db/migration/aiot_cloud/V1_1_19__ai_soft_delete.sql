-- =============================================================================
-- Implements [BO-P1-1] AI 5 表补齐逻辑删除（is_deleted）
-- 依据 docs/adr/0013-ops-persistence-and-operator-audit.md（用户裁决：统一软删）
--
-- 现状：ai_* 表无 is_deleted，删除即物理丢失，软删语义与业务表不一致。
-- 决策：统一补 is_deleted tinyint NOT NULL DEFAULT 0，历史行视为未删除。
-- 幂等：Flyway 版本化迁移，一次性 apply。回滚：DROP COLUMN is_deleted。
-- =============================================================================

ALTER TABLE `ai_diagnosis_record`          ADD COLUMN `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除';

ALTER TABLE `ai_feedback_record`           ADD COLUMN `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除';

ALTER TABLE `ai_case_library`              ADD COLUMN `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除';

ALTER TABLE `ai_mysql_write_outbox`        ADD COLUMN `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除';

ALTER TABLE `ai_case_materialization_task` ADD COLUMN `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除';

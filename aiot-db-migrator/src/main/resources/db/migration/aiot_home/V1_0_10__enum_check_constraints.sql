-- =============================================================================
-- Implements [BO-P2-1] 关键枚举 DB 级 CHECK 约束（aiot_home）
-- 依据 docs/adr/0013-ops-persistence-and-operator-audit.md
--
-- 取值来源：V1_0_0 DDL 注释（role 1-Owner/2-Admin/3-Member；status 1-PENDING..4-FAILED）。
-- 幂等：Flyway 版本化迁移，一次性 apply。回滚：DROP CONSTRAINT。
-- =============================================================================

ALTER TABLE `home_member`
    ADD CONSTRAINT `ck_home_member_role` CHECK (`role` IN (1, 2, 3));

ALTER TABLE `home_delete_compensation_task`
    ADD CONSTRAINT `ck_home_compensation_status` CHECK (`status` IN (1, 2, 3, 4));

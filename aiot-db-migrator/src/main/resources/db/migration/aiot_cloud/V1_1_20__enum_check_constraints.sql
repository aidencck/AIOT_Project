-- =============================================================================
-- Implements [BO-P2-1] 关键枚举 DB 级 CHECK 约束（aiot_cloud）
-- 依据 docs/adr/0013-ops-persistence-and-operator-audit.md
--
-- 现状：role/status 仅注释约定，DB 可写非法值。对域内确定的枚举加 CHECK 入库层拦截。
-- 取值来源：V1_0_0/V1_1_16 DDL 注释（role 1-Owner/2-Admin/3-Member；status 1-PENDING..4-FAILED）。
-- 幂等：Flyway 版本化迁移，一次性 apply。回滚：DROP CONSTRAINT。
-- =============================================================================

ALTER TABLE `tenant_member`
    ADD CONSTRAINT `ck_tenant_member_role` CHECK (`role` IN (1, 2, 3));

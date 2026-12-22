-- =============================================================================
-- Implements [BO-2] 唯一键口径修复：软删复用（aiot_home 库）
--
-- 与 aiot_cloud V1_1_14 同源（见 docs/adr/0009-unique-key-tenant-scope-and-soft-delete.md）。
-- 均为**放宽**（新键为旧键超集），既有数据不触发重复键，无需数据清理。
--
--   1) user_info.uk_phone (phone)
--        -> uk_user_info_phone_deleted(phone, is_deleted)
--      决策 D1：phone 保持「全局账号」语义（**不加 tenant_id**，一个手机号对应一个
--      账号），仅补齐软删复用——账号注销后同一手机号可重新注册（原实现被软删行占用）。
--
--   2) home_member.uk_home_user (home_id, user_id)
--        -> uk_home_member_home_user_deleted(home_id, user_id, is_deleted)
--      成员退出家庭后重新入群（同 home+user）不再被软删行占用。
--
-- 幂等性：Flyway 版本化迁移一次性顺序 apply（与 V1_0_7 既有风格一致）。
-- 回滚：DROP 新键 + ADD 回旧键（见 ADR-0009 回滚策略）。
-- =============================================================================

ALTER TABLE `user_info`
    DROP INDEX `uk_phone`,
    ADD UNIQUE KEY `uk_user_info_phone_deleted` (`phone`, `is_deleted`);

ALTER TABLE `home_member`
    DROP INDEX `uk_home_user`,
    ADD UNIQUE KEY `uk_home_member_home_user_deleted` (`home_id`, `user_id`, `is_deleted`);

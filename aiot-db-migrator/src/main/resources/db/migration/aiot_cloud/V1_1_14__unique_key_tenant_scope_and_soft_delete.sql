-- =============================================================================
-- Implements [BO-1][BO-2] 唯一键口径修复：租户维度上收 + 软删复用
--
-- 背景（见 docs/adr/0009-unique-key-tenant-scope-and-soft-delete.md）：
--   V1_1_13 已为全表补齐 tenant_id，但唯一键仍停留在「全局」口径，隔离维度与
--   约束维度错配：租户 A 已占用的 product_key / device_name / version，租户 B
--   无法复用（被全局唯一键误拦）；同时 device_info.device_sn 唯一键未含 is_deleted，
--   软删后同一序列号无法复用（与其 name 唯一键 uk_product_device_name_deleted 口径不一致）。
--
-- 修复（均为**放宽**：新键为旧键超集，既有数据（tenant_id 默认 'platform'）
--   不会触发重复键，无需数据清理；DROP+ADD 在同一迁移内原子完成）：
--   1) product_info.uk_product_key
--        -> uk_product_info_tenant_key(tenant_id, product_key)
--   2) device_info.uk_product_device_name_deleted
--        -> uk_device_info_tenant_prod_name(tenant_id, product_key, device_name, is_deleted)
--   3) firmware_package.uk_product_version
--        -> uk_firmware_pkg_tenant_prod_ver(tenant_id, product_key, version)
--   4) device_info.uk_device_sn
--        -> uk_device_info_sn_deleted(device_sn, is_deleted)
--
-- 保持不变的平台级身份键（跨租户全局唯一，见 ADR-0009 决策 D3/D4）：
--   uk_global_device_id / uk_auth_identity / uk_package_id
--
-- 幂等性：Flyway 版本化迁移一次性顺序 apply（与 V1_1_13 既有风格一致）。
-- 回滚：DROP 新键 + ADD 回旧键（见 ADR-0009 回滚策略）。
-- =============================================================================

ALTER TABLE `product_info`
    DROP INDEX `uk_product_key`,
    ADD UNIQUE KEY `uk_product_info_tenant_key` (`tenant_id`, `product_key`);

ALTER TABLE `device_info`
    DROP INDEX `uk_product_device_name_deleted`,
    ADD UNIQUE KEY `uk_device_info_tenant_prod_name` (`tenant_id`, `product_key`, `device_name`, `is_deleted`);

ALTER TABLE `firmware_package`
    DROP INDEX `uk_product_version`,
    ADD UNIQUE KEY `uk_firmware_pkg_tenant_prod_ver` (`tenant_id`, `product_key`, `version`);

ALTER TABLE `device_info`
    DROP INDEX `uk_device_sn`,
    ADD UNIQUE KEY `uk_device_info_sn_deleted` (`device_sn`, `is_deleted`);

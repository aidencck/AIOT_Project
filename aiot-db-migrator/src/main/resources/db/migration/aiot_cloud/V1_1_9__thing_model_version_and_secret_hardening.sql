-- =============================================================================
-- Sprint2 业务闭环补齐（AC-1.2 / AC-4.2）
--
-- AC-1.2：物模型 thingModelJson 强校验后保存，并绑定唯一版本号。
--         -> product_info 增加 thing_model_version，作为物模型版本唯一标识（服务端每次变更递增）。
--
-- AC-4.2：deviceSecret 以不可读形式落库，防止拖库后明文泄漏。
--         -> device_credential 增加 device_secret_hash（SHA-256 指纹，用于完整性/审计）；
--            device_secret 列改为存放密文（前缀 enc:v1:，AES-256-GCM），历史明文自动向后兼容。
--
-- 可剥离/可观察：仅新增两列，不改动既有约束与数据，兼容历史行（thing_model_version 默认 1.0.0，
--            device_secret_hash 允许为空）。
-- =============================================================================

ALTER TABLE `product_info`
    ADD COLUMN `thing_model_version` varchar(32) NOT NULL DEFAULT '1.0.0' COMMENT '物模型版本号（AC-1.2）' AFTER `thing_model_json`;

ALTER TABLE `device_credential`
    ADD COLUMN `device_secret_hash` varchar(64) DEFAULT NULL COMMENT '设备密钥SHA-256指纹（AC-4.2 防拖库；device_secret 为密文）' AFTER `device_secret`;

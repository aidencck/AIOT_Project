-- =============================================================================
-- Implements [T1] 商业化计量底座：用量计量 + 订阅/套餐 + 配额（GAP-01/02/03）
--
-- 依据 docs/adr/0014-commercialization-metering-and-self-service-scope.md 与
--      docs/tasks/COMMERCIALIZATION_CORE_TASKS.md（T1）；本迁移取代 ADR-0008 中
--      「计费/计量/套餐边界外冻结」的商业域条款（数据域冻结 ADR-0007 不变）。
--
-- 新增三张事实表（均为**新增表**，不触碰存量业务表；无外键；逻辑删除 is_deleted）：
--   1) usage_metering —— 租户级用量计量事实源（GAP-01：用量计量）
--   2) tenant_plan    —— 租户订阅/套餐事实源（GAP-02：订阅/套餐）
--   3) tenant_quota   —— 租户配额（超配拦截，配合 GAP-01/02）
--
-- 隔离与唯一键（ADR-0004 多租户 / ADR-0009 唯一键 tenant 作用域）：
--   三表均带 tenant_id varchar(32) NOT NULL；唯一键以 tenant_id 为前缀作用域，
--   使「用量/套餐/配额」不跨租户串号（同 metric/plan/quota 在不同租户各自独立）。
--   注：本三表进入 aiot-device-service 的 aiot.tenant.ignore-tables，按 tenant_id 显式过滤，
--       与 tenant_member 同策略（避免行级拦截器二次追加 tenant_id）。
--
-- 幂等：Flyway 版本化迁移，由 flyway_schema_history_aiot_cloud 保证一次性顺序 apply，
--       直写 CREATE TABLE IF NOT EXISTS（与 V1_1_13__multi_tenant.sql 既有风格一致）。
-- =============================================================================

-- 1. 租户用量计量事实表（GAP-01：usage metering）
CREATE TABLE IF NOT EXISTS `usage_metering` (
  `id` varchar(32) NOT NULL COMMENT '主键ID',
  `tenant_id` varchar(32) NOT NULL COMMENT '租户ID（ADR-0004/0009 隔离维度）',
  `metric_key` varchar(64) NOT NULL COMMENT '计量维度键，如 device.online.count / ai.diagnosis.count',
  `meter_period` varchar(16) NOT NULL COMMENT '计量周期，如 2026-12（月）或 2026-12-23（日）',
  `quantity` bigint NOT NULL DEFAULT 0 COMMENT '周期内累计用量',
  `unit` varchar(16) DEFAULT NULL COMMENT '计量单位，如 count / kb / call',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_usage_metering_tmk` (`tenant_id`, `metric_key`, `meter_period`),
  KEY `idx_usage_metering_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='租户用量计量事实表（GAP-01）';

-- 2. 租户订阅/套餐事实表（GAP-02：subscription / plan）
CREATE TABLE IF NOT EXISTS `tenant_plan` (
  `id` varchar(32) NOT NULL COMMENT '主键ID',
  `tenant_id` varchar(32) NOT NULL COMMENT '租户ID（ADR-0004/0009 隔离维度）',
  `plan_code` varchar(32) NOT NULL COMMENT '套餐编码，如 free / pro / enterprise',
  `plan_name` varchar(64) DEFAULT NULL COMMENT '套餐名称',
  `status` tinyint NOT NULL DEFAULT 1 COMMENT '状态 1-生效 0-停用',
  `effective_from` datetime DEFAULT NULL COMMENT '生效时间',
  `effective_to` datetime DEFAULT NULL COMMENT '失效时间',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tenant_plan_tp` (`tenant_id`, `plan_code`),
  KEY `idx_tenant_plan_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='租户订阅/套餐事实表（GAP-02）';

-- 3. 租户配额表（超配拦截；配合 GAP-01/02）
CREATE TABLE IF NOT EXISTS `tenant_quota` (
  `id` varchar(32) NOT NULL COMMENT '主键ID',
  `tenant_id` varchar(32) NOT NULL COMMENT '租户ID（ADR-0004/0009 隔离维度）',
  `quota_key` varchar(64) NOT NULL COMMENT '配额维度键，建议与 metric_key 对齐',
  `quota_limit` bigint NOT NULL COMMENT '周期内配额上限',
  `used` bigint NOT NULL DEFAULT 0 COMMENT '周期内已用量',
  `period` varchar(16) DEFAULT NULL COMMENT '配额周期，如 2026-12',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tenant_quota_tqp` (`tenant_id`, `quota_key`, `period`),
  KEY `idx_tenant_quota_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='租户配额表（超配拦截）';

-- =============================================================================
-- 回滚策略（对称回退，后建先删；三张均为新增表，DROP 不影响存量业务表）：
--   DROP TABLE IF EXISTS `tenant_quota`;
--   DROP TABLE IF EXISTS `tenant_plan`;
--   DROP TABLE IF EXISTS `usage_metering`;
--   配套：移除 aiot-device-service application.yml 中三表的 aiot.tenant.ignore-tables 条目，
--         并删除 Java 侧 UsageMetering / TenantPlan / TenantQuota 实体、Mapper、Repository
--         与 MeteringService/Impl（详见 docs/tasks/EVIDENCE_COMMERCIAL_METERING.md）。
-- =============================================================================

-- =============================================================================
-- Implements [BO-P0-1] 运维域持久化：告警/工单/审计从 Redis 迁至 MySQL
-- 依据 docs/adr/0013-ops-persistence-and-operator-audit.md
--
-- 现状：aiot-rule-engine 的 OpsRecordRepository 仅写 Redis Hash
--       （aiot:ops:alarms | aiot:ops:work-orders | aiot:ops:audits），
--       重启/驱逐即审计链断裂，且无 tenant_id（违反 ADR-0004）。
--
-- 决策：归属 aiot_cloud 库（与设备/规则同库）；Redis 降级为缓存，MySQL 为 SSOT。
--       三表统一含 tenant_id + is_deleted + create_by/update_by。
--       时间戳沿用模型既有 epoch millis（bigint），不改动 API 契约。
--
-- 幂等：Flyway 版本化迁移，一次性 apply。回滚：DROP TABLE ops_alarm|ops_work_order|ops_audit。
-- =============================================================================

CREATE TABLE IF NOT EXISTS `ops_alarm` (
  `alarm_id` varchar(64) NOT NULL COMMENT '告警ID',
  `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID',
  `rule_id` varchar(64) DEFAULT NULL COMMENT '规则ID',
  `event_id` varchar(64) DEFAULT NULL COMMENT '事件ID',
  `device_id` varchar(64) DEFAULT NULL COMMENT '设备ID',
  `global_device_id` varchar(64) DEFAULT NULL COMMENT '全局设备ID',
  `auth_identity` varchar(128) DEFAULT NULL COMMENT '认证身份',
  `device_sn` varchar(64) DEFAULT NULL COMMENT '设备序列号',
  `event_type` varchar(64) DEFAULT NULL COMMENT '事件类型',
  `level` varchar(16) DEFAULT NULL COMMENT '告警级别',
  `status` varchar(16) DEFAULT NULL COMMENT '告警状态',
  `occurred_at` bigint DEFAULT NULL COMMENT '发生时间(epoch millis)',
  `acknowledged_at` bigint DEFAULT NULL COMMENT '确认时间',
  `acknowledged_by` varchar(64) DEFAULT NULL COMMENT '确认人',
  `resolved_at` bigint DEFAULT NULL COMMENT '解决时间',
  `resolved_by` varchar(64) DEFAULT NULL COMMENT '解决人',
  `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)',
  `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)',
  `created_at` bigint DEFAULT NULL COMMENT '创建时间',
  `updated_at` bigint DEFAULT NULL COMMENT '更新时间',
  `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除',
  PRIMARY KEY (`alarm_id`),
  KEY `idx_ops_alarm_tenant` (`tenant_id`),
  KEY `idx_ops_alarm_device` (`device_id`),
  KEY `idx_ops_alarm_status` (`tenant_id`, `status`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='运维告警';

CREATE TABLE IF NOT EXISTS `ops_work_order` (
  `work_order_id` varchar(64) NOT NULL COMMENT '工单ID',
  `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID',
  `alarm_id` varchar(64) DEFAULT NULL COMMENT '关联告警ID',
  `device_id` varchar(64) DEFAULT NULL COMMENT '设备ID',
  `global_device_id` varchar(64) DEFAULT NULL COMMENT '全局设备ID',
  `auth_identity` varchar(128) DEFAULT NULL COMMENT '认证身份',
  `device_sn` varchar(64) DEFAULT NULL COMMENT '设备序列号',
  `priority` varchar(16) DEFAULT NULL COMMENT '优先级',
  `status` varchar(16) DEFAULT NULL COMMENT '工单状态',
  `assignee` varchar(64) DEFAULT NULL COMMENT '处理人',
  `responded_at` bigint DEFAULT NULL COMMENT '响应时间',
  `resolved_at` bigint DEFAULT NULL COMMENT '解决时间',
  `result` varchar(512) DEFAULT NULL COMMENT '处理结果',
  `sla_minutes` int DEFAULT NULL COMMENT 'SLA 时长(分钟)',
  `due_at` bigint DEFAULT NULL COMMENT '截止时间',
  `sla_breached` tinyint DEFAULT NULL COMMENT '是否超时',
  `create_by` varchar(64) DEFAULT NULL COMMENT '创建人(审计)',
  `update_by` varchar(64) DEFAULT NULL COMMENT '更新人(审计)',
  `created_at` bigint DEFAULT NULL COMMENT '创建时间',
  `updated_at` bigint DEFAULT NULL COMMENT '更新时间',
  `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除',
  PRIMARY KEY (`work_order_id`),
  KEY `idx_ops_wo_tenant` (`tenant_id`),
  KEY `idx_ops_wo_alarm` (`alarm_id`),
  KEY `idx_ops_wo_status` (`tenant_id`, `status`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='运维工单';

CREATE TABLE IF NOT EXISTS `ops_audit` (
  `audit_id` varchar(64) NOT NULL COMMENT '审计ID',
  `tenant_id` varchar(32) NOT NULL DEFAULT 'platform' COMMENT '租户ID',
  `event_type` varchar(64) DEFAULT NULL COMMENT '事件类型',
  `operator` varchar(64) DEFAULT NULL COMMENT '操作人',
  `target_id` varchar(64) DEFAULT NULL COMMENT '目标对象ID',
  `details` varchar(1024) DEFAULT NULL COMMENT '详情',
  `trace_id` varchar(64) DEFAULT NULL COMMENT '链路追踪ID',
  `created_at` bigint DEFAULT NULL COMMENT '创建时间',
  `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除',
  PRIMARY KEY (`audit_id`),
  KEY `idx_ops_audit_tenant` (`tenant_id`),
  KEY `idx_ops_audit_target` (`target_id`),
  KEY `idx_ops_audit_trace` (`trace_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='运维审计';

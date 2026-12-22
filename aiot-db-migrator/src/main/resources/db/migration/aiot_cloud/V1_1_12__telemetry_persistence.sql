-- =============================================================================
-- Implements [D5/W2.3] 遥测持久化：时序表
--
-- 新增 device_telemetry 表，承载物模型属性上报（TELEMETRY_PROPERTY_REPORT）的时序快照。
--   - event_id 为幂等键（唯一索引），消费侧按 event_id 去重，重复上报直接跳过；
--   - properties_json 存物模型属性快照 JSON，properties 为空时存 {}；
--   - (device_id, event_time) 联合索引服务「按设备 + 时间范围倒序查询」；
--   - event_time 为 datetime(3)，保留毫秒精度对齐上报 timestamp；
--   - 无外键，兼容多租户与历史数据，仅新增表，不改动既有结构。
-- =============================================================================

CREATE TABLE IF NOT EXISTS `device_telemetry` (
  `id` varchar(32) NOT NULL COMMENT '主键',
  `event_id` varchar(64) NOT NULL COMMENT '遥测事件幂等键',
  `device_id` varchar(64) NOT NULL COMMENT '设备全局ID',
  `product_key` varchar(64) DEFAULT NULL COMMENT '产品Key',
  `device_name` varchar(128) DEFAULT NULL COMMENT '设备名',
  `properties_json` text NOT NULL COMMENT '物模型属性快照 JSON',
  `event_time` datetime(3) NOT NULL COMMENT '上报时间（毫秒精度）',
  `trace_id` varchar(64) DEFAULT NULL COMMENT '链路追踪ID',
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '落库时间',
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_device_telemetry_event` (`event_id`),
  KEY `idx_device_telemetry_device_time` (`device_id`, `event_time`),
  KEY `idx_device_telemetry_event_time` (`event_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备遥测（物模型属性上报）时序表';

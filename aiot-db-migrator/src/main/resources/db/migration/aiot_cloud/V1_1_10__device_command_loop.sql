-- =============================================================================
-- Implements [D1/W2.2] 指令下发闭环：desired -> downlink -> ack -> 影子收敛
--
-- 新增 device_command 表，承载云端指令下行（COMMAND_DISPATCH）与设备回执（COMMAND_ACK）
-- 的生命周期：PENDING -> SENT -> ACKED / FAILED / TIMEOUT。
--   - command_id 为幂等键（唯一索引），ack 通过它关联 downlink；
--   - status 用于超时扫描（PENDING/SENT -> TIMEOUT）；
--   - 无外键，兼容历史与多租户，仅新增表，不改动既有数据。
-- =============================================================================

CREATE TABLE IF NOT EXISTS `device_command` (
  `id` varchar(32) NOT NULL COMMENT '主键',
  `command_id` varchar(64) NOT NULL COMMENT '指令唯一ID（幂等键，ack 关联 downlink）',
  `device_id` varchar(64) NOT NULL COMMENT '目标设备全局ID',
  `product_key` varchar(64) DEFAULT NULL COMMENT '产品Key（下行 topic 拼接）',
  `device_name` varchar(64) DEFAULT NULL COMMENT '设备名（下行 topic 拼接）',
  `command_name` varchar(64) NOT NULL COMMENT '指令名称',
  `params_json` text COMMENT '指令参数JSON',
  `status` varchar(16) NOT NULL DEFAULT 'PENDING' COMMENT '指令状态 PENDING/SENT/ACKED/FAILED/TIMEOUT',
  `message_id` varchar(64) DEFAULT NULL COMMENT '下行消息ID（MQTT/EMQX 侧）',
  `error_message` varchar(512) DEFAULT NULL COMMENT '失败原因（FAILED/TIMEOUT）',
  `source` varchar(16) DEFAULT NULL COMMENT '指令来源 SHADOW/DIRECT',
  `trace_id` varchar(64) DEFAULT NULL COMMENT '链路追踪ID',
  `created_at` datetime DEFAULT NULL COMMENT '下发时间',
  `updated_at` datetime DEFAULT NULL COMMENT '更新时间',
  `acked_at` datetime DEFAULT NULL COMMENT '回执时间',
  `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '逻辑删除 0-未删除 1-已删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_device_command_command_id` (`command_id`),
  KEY `idx_device_command_device` (`device_id`),
  KEY `idx_device_command_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备指令下发闭环表';

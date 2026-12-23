-- =============================================================================
-- Implements [P0-C] AI 规则草稿业务唯一键（防并发/重复提交产生重复草稿）
--
-- 背景（产品验收报告 P0-C 之二）：规则草稿创建路径存在 TOCTOU（检查后使用）竞态，
--   且缺唯一键——并发/重复提交同一草稿时可能产生重复记录；DB 层无唯一约束兜底。
--
-- 业务唯一键语义：一条「活跃草稿」由它面向的 (事件类型, 设备) 唯一确定——
--   aiot-rule-engine 的 RuleLifecycleService.draftRule 与 AiRuleDraftGenerationService
--   均以 (conditionEventType, conditionDeviceId) 判定「草稿是否已存在」（见既有查重逻辑），
--   故草稿的自然唯一键 = (condition_event_type, condition_device_id)。
--   注 1：规则仓储 aiot:rule:definitions 为全局口径（非租户分片），故唯一键不含 tenant_id，
--         与存储口径一致；tenant_id 列仍保留以满足多租户覆盖门禁（check_tenant_coverage.sh）。
--   注 2：condition_device_id 允许为 NULL（全局规则）；MySQL 唯一索引视 NULL 互不相等，
--         故多个「无设备」草稿不会互相冲突（宽松语义，与查重逻辑 Objects.equals 对齐）。
--
-- 双保险：本表是 DB 层唯一索引兜底；应用层另有 Redis SETNX 原子占位
--   （RuleLifecycleService.draftRule），并在插入本表命中冲突时捕获 DuplicateKeyException
--   做幂等处理。MySQL 分组持久化默认关闭（aiot.ai.persistence.mysql.enabled=false），
--   关闭时本兜底降级为 no-op，仅 Redis 占位生效（默认部署仍可关闭 TOCTOU 窗口）。
--
-- 清洗前置条件（若目标环境本表已有历史重复数据，建唯一键前必须先人工去重，保留最早一条）：
--   DELETE d1 FROM ai_rule_draft d1
--   JOIN ai_rule_draft d2
--     ON d1.condition_event_type = d2.condition_event_type
--    AND COALESCE(d1.condition_device_id,'') = COALESCE(d2.condition_device_id,'')
--    AND d1.id > d2.id;
--   （本表为 V1_1_23 新建，全新环境无历史数据，无需清洗；语句供存量环境迁移参考。）
--
-- 幂等性/回滚：Flyway 版本化迁移一次性顺序 apply；回滚 DROP TABLE ai_rule_draft。
-- =============================================================================

CREATE TABLE IF NOT EXISTS `ai_rule_draft` (
  `id`                   bigint       NOT NULL AUTO_INCREMENT COMMENT '自增主键',
  `tenant_id`            varchar(32)  NOT NULL DEFAULT 'platform' COMMENT '租户ID',
  `rule_id`              varchar(64)  NOT NULL COMMENT '草稿规则ID（Redis aiot:rule:definitions 的 field）',
  `condition_event_type` varchar(64)  NOT NULL COMMENT '条件事件类型（唯一键组成）',
  `condition_device_id`  varchar(64)  DEFAULT NULL COMMENT '条件设备ID（唯一键组成，可空=全局规则）',
  `status`               varchar(16)  NOT NULL DEFAULT 'DRAFT' COMMENT '草稿状态（本表仅登记活跃草稿）',
  `created_at`           datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_ai_rule_draft_scope` (`condition_event_type`, `condition_device_id`),
  KEY `idx_ai_rule_draft_rule_id` (`rule_id`),
  KEY `idx_ai_rule_draft_tenant` (`tenant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI 规则草稿唯一键登记（防并发重复草稿）';

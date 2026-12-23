# ADR-0015：指令状态机 DB 级 CHECK 约束 与 规则草稿唯一键（数据层双重兜底）

| 项 | 内容 |
|---|---|
| 状态 | 已接受 |
| 日期 | 2026-12-23 |
| 决策人 | 架构师（vibe-ops-master 编排） |
| 关联风险 | 见 `.trae/knowledge/known-risks.md`（R6 影子收敛 / R7 键口径 / F9 依赖豁免） |
| 关联需求/PR | `docs/product/PRODUCT_ACCEPTANCE_REPORT_2026-12-23.md` P0-C（数据正确性） |
| 取代/被取代 | 无 |

## 背景与问题

两条**数据正确性边界**在应用层单点兜底、DB 层无防线，形成「检查后使用（TOCTOU）」与「非法态可写入」两类风险：

1. **指令状态机无 DB 约束**：`device_command`（`V1_1_10__device_command_loop.sql` 新建）的 `status` 列此前仅靠列注释约定取值集（`PENDING/SENT/ACKED/FAILED/TIMEOUT`），DB 层无 CHECK。任何绕过 `DeviceCommandServiceImpl` 状态跃迁白名单的写入（脚本/手工/未知消费者）都能落非法态，`reported` 永不收敛（与 R6 同源，阻断指令下发闭环正确性）。
2. **规则草稿唯一性缺 DB 兜底**：`ai-rule-engine` 的 `RuleLifecycleService.draftRule` / `AiRuleDraftGenerationService` 以 `(conditionEventType, conditionDeviceId)` 判定「草稿是否已存在」，属「先查后插」，并发/重复提交时产生重复草稿；现有 Redis `SETNX` 占位只在 MySQL 分组持久化开启时才有 DB 侧第二道防线。

证据：`aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_22__device_command_status_check.sql`、`aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_23__ai_rule_draft_unique_key.sql`。

## 决策

采用「应用层白名单 + DB 层约束」双重兜底：为 `device_command.status` 增加 DB 级 `CHECK` 约束（取值集与 `V1_1_10` 列注释、`DeviceCommandServiceImpl` 状态常量一致），并为 `ai_rule_draft` 建立业务唯一键 `uk_ai_rule_draft_scope(condition_event_type, condition_device_id)`。

## 备选方案

| 方案 | 说明 | 成本 | 风险 | 结论 |
|---|---|---|---|---|
| A | 仅应用层校验（现状） | 低 | 越权/旁路写入无防线；TOCTOU 竞态 | 否决（边界无独立兜底） |
| B | 应用层白名单 + DB 层 CHECK/唯一键双防线 | 中（2 个 Flyway 迁移） | CHECK 依赖 MySQL ≥ 8.0.16（本项目满足）；唯一键需存量去重前置 | **采纳** |

## 影响面

| 维度 | 影响 | 需同步项 |
|---|---|---|
| 表结构 | `device_command` 增 `ck_device_command_status`；新建 `ai_rule_draft` + 唯一键 | `aiot-db-migrator` Flyway（`V1_1_22` / `V1_1_23`，尾附对称回滚） |
| 服务职责 | `rule-engine` 草稿落库幂等（`DuplicateKeyException` 捕获） | `.trae/knowledge/architecture-map.md` §1 + `scripts/lib/services.json` |
| 路由/接口 | 无新增对外路由；仅鉴权契约回归测试 | Gateway `application.yml` + 契约测试（`*AuthContractTest`） |
| 事件/DTO | 无变更 | `edge/contracts/*.schema.json`（未触） |
| 前端 | 无变更 | `aiot-admin-web/src/**`（未触） |

## 落地子任务拆分

1. `V1_1_22`：`device_command` 增 CHECK 约束，取值集 = `('PENDING','SENT','ACKED','FAILED','TIMEOUT')`（验收：迁移 validate 0 失败）。
2. `V1_1_23`：新建 `ai_rule_draft` + `uk_ai_rule_draft_scope`（验收：唯一键命中并发重复提交为 `DuplicateKeyException`）。
3. 鉴权契约回归：`ProductControllerAuthContractTest` / `AiRuleControllerAuthContractTest` / `AiRuleDraftControllerAuthContractTest` / `DeadLetterControllerAuthContractTest`（验收：越权用例 100% 拦截）。

## 回滚策略

- `V1_1_22`：`ALTER TABLE device_command DROP CONSTRAINT ck_device_command_status;`
- `V1_1_23`：`DROP TABLE ai_rule_draft;`（本表为 V1_1_23 新建，无历史数据耦合）
- 双防线任一可独立回退；应用层白名单不因 DB 回滚而失效。

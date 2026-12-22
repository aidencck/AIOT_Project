# ADR-0003：AI 闭环幂等键确定性化与案例物化重试终态

| 项 | 内容 |
|---|---|
| 状态 | 已接受 |
| 日期 | 2026-12-22 |
| 决策人 | TL / 架构（AI 闭环数据面） |
| 关联风险 | 见 `.trae/knowledge/known-risks.md`（重复上报/幂等一致性类结构缺口） |
| 关联需求/PR | `docs/architecture-deliverables/A08_整体验收报告_2026-12-22.md` P0-2 / P0-3 / P0-4 / P0-5 |
| 取代/被取代 | 无 |

## 背景与问题

A08 整体验收判定 4 个一致性 P0：AI 闭环（`Edge-Agent → Rule-Engine → Cloud AI → Feedback → 案例库`）在**重复上报**场景下不满足「恰好一次」前提。

现状（决策前）：
- `diagnosis_id` 用 `UUID.randomUUID()` 生成（`AiDiagnosisService`），`event_id` 仅落库、未进唯一键 → 同一 `event_id` 重复上报产生多条诊断。
- `ingestEdgeReport` 入库前无 `(event_id, scene_type)` 查重 → 边缘重复投递即重复诊断。
- `feedback_id` 随机生成、无 `(diagnosis_id, operator_id)` 唯一约束 → 同一操作者重复反馈产生多条反馈。
- `requeueCaseTask` 无重试上限 → 毒消息（物化必失败）永久重排，队列不收敛。

同仓已有正确范式可直接对齐：规则执行用 Redis `SETNX`、`ai_mysql_write_outbox` 有 `MAX_RETRY_COUNT=5` + `dead_letter` 终态。故 P0-2~5 属**未对齐**而非无解。

## 决策

**AI 闭环统一采用「确定性幂等键 + DB 唯一约束兜底 + 有界重试终态」，与既有 Outbox 范式对齐。**

- 诊断键：有非空 `eventId` 时 `diagnosis_id = UUID.nameUUIDFromBytes((sceneType + ":" + eventId))`（确定性）；无 `eventId` 的直连诊断退化为随机 UUID。入库前 `findByEventIdAndSceneType` 命中即返回既有诊断、不重复 insert。
- 诊断唯一约束：`ai_diagnosis_record UNIQUE (event_id, scene_type)`（MySQL 允许多行 `event_id IS NULL`，兼容直连诊断）。
- 反馈键：`feedback_id = UUID.nameUUIDFromBytes((diagnosisId + ":" + operatorId))`；唯一约束 `ai_feedback_record UNIQUE (diagnosis_id, operator_id)`；命中返回 `DUPLICATE_FEEDBACK`。
- 案例物化终态：`ai_case_materialization_task` 新增 `status` 列；`requeueCaseTask` 以 `MAX_RETRY_COUNT=5` 为上限，达上限置 `status='DEAD'` 并 `log.warn`，不再重排；`listPending/countPending/findOldestQueuedAt` 全部排除 `status='DEAD'`。

证据（可复现，结构变更落痕于本次边界类变更）：
- `aiot-rule-engine/src/main/java/com/aiot/rule/service/AiDiagnosisService.java`（`resolveDiagnosisId` / `deterministicId` / 查重分支 / `requeueCaseTask` 上限）。
- `aiot-rule-engine/src/main/java/com/aiot/rule/repository/AiDiagnosisRecordRepository.java`（`findByEventIdAndSceneType`）、`AiFeedbackRecordRepository.java`（`findByDiagnosisIdAndOperatorId`）、`AiMysqlRecordReader.java`（RowMapper + 查重）。
- `aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_11__ai_idempotency_constraints.sql`（清历史重复 → 建 2 唯一键 → 加 `status` 列）。
- 单测：`AiDiagnosisServiceTest`（+5 幂等/终态用例）、`AiCaseMaterializationTaskRepositoryTest`（适配 `status` 参数）。

## 备选方案

| 方案 | 说明 | 成本 | 风险 | 结论 |
|---|---|---|---|---|
| A（采纳） | 确定性 UUID（`nameUUIDFromBytes`）+ DB 唯一约束 + `MAX_RETRY_COUNT=5`/`DEAD` 终态 | 中 | 迁移需先清历史重复行（幂等、保留 id 最小行） | 采纳：与既有 Outbox 范式同构，可就地收敛 |
| B | 仅应用层查重（不加 DB 唯一约束） | 低 | 并发下查重存在竞态窗口（check-then-act），仍可能重复落库 | 否决：无法保证 DB 层唯一性 |
| C | 引入分布式去重（Redis SETNX 幂等表） | 高 | 跨 Redis/MySQL 强依赖，幂等语义分裂在两处 | 否决：与「DB 唯一约束兜底」重复，增复杂度 |

## 影响面

| 维度 | 影响 | 需同步项 |
|---|---|---|
| 表结构 | `ai_diagnosis_record` 加 `UNIQUE (event_id, scene_type)`；`ai_feedback_record` 加 `UNIQUE (diagnosis_id, operator_id)`；`ai_case_materialization_task` 加 `status VARCHAR(16) NOT NULL DEFAULT 'QUEUED'` | `aiot-db-migrator` Flyway `V1_1_11__ai_idempotency_constraints.sql`（版本号与并发 data-plane 迁移 `V1_1_12__telemetry_persistence.sql` 已错开，无冲突） |
| 服务职责 | 无（仅 rule-engine 内部读写路径调整） | — |
| 路由/接口 | 无（`feedback()` 新增 `DUPLICATE_FEEDBACK` 返回态） | 契约测试 |
| 事件/DTO | 无 | — |
| 前端 | 无 | — |

## 落地子任务拆分

1. `AiDiagnosisService`：`resolveDiagnosisId`/`deterministicId` + `ingestEdgeReport` 查重 + `feedback` 确定性键 + `requeueCaseTask` 上限。验收：`AiDiagnosisServiceTest` 全绿（含幂等/终态用例）。
2. Repository：`findByEventIdAndSceneType` / `findByDiagnosisIdAndOperatorId` / RowMapper 抽取 + 终态过滤。验收：`AiCaseMaterializationTaskRepositoryTest` 全绿。
3. Flyway `V1_1_11__ai_idempotency_constraints.sql`：按 FK 顺序清历史重复 → 建唯一键 → 加 `status` 列。验收：`./aiotctl migrate --db all` validate 0 失败（迁移幂等可重放）。

## 回滚策略

- 代码回滚：`git checkout --` 恢复 `AiDiagnosisService`/Repository 随机键与无上限重排逻辑。
- 迁移回滚：`DROP INDEX uk_ai_diagnosis_record_event_scene` / `uk_ai_feedback_record_diag_operator`；`ALTER TABLE ai_case_materialization_task DROP COLUMN status`（新增列，drop 即回退）。注意唯一键回退后不再具备 DB 层幂等兜底。
- 数据回滚：迁移的清理动作为「保留 id 最小行、删重复行」，不可逆还原被删行；如需保全，执行前对三表做逻辑备份。

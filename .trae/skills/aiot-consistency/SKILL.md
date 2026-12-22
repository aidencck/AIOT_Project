---
name: "aiot-consistency"
description: "分析 AIoT 数据链路的一致性与幂等性（幂等键/唯一约束用错字段、重复上报/反馈去重、Outbox 死信、案例物化重试队列上限、异步回填丢失窗口）。当用户询问幂等、一致性、重复数据、恰好一次语义时触发。"
---

# AIoT 一致性/幂等分析（Consistency / Idempotency）

## 定位
只读一致性分析，绑定项目 Agent [`consistency-analyzer`](../agents/consistency-analyzer.md)。定位数据链路写路径的幂等键缺失/用错字段、唯一约束缺失、重复写入/重复物化、重试队列无终止条件（无限重放）、异步回填丢失窗口。

## 触发条件
- 用户要求「幂等 / 一致性 / 重复数据 / 恰好一次语义 / 去重」分析
- 数据链路改动后复核：事件摄入 → 诊断落库 → 边缘上报 → 反馈 → 案例物化 → 规则草稿

**何时不触发**（负面清单，避免越界）：
| 诉求 | 改用 |
|---|---|
| 纯 schema/枚举合规 | `aiot-schema-validator` |
| 纯系统边界/可剥离 | `aiot-system-boundary` |
| 纯安全审计 | `aiot-security-audit` |
| 纯测试覆盖缺口 | `aiot-test-coverage` |

## 检查范围（事实源，先读后判）
活跃写链路 6 节点，逐节点锚定实现与**当前幂等键现状**（用于判断「用错字段」而非只看「是否缺失」）：

| 链路节点 | 实现（文件:行） | 幂等键现状 |
|---|---|---|
| 事件摄入 | `DeviceEventSubscriber.onMessage` | XREADGROUP + 重试3 + DLQ + ACK；DLQ 消费侧无 PEL 去重治理 |
| AI 诊断落库 | `AiMysqlRecordWriter.UPSERT_DIAGNOSIS_SQL` | 唯一键 = `diagnosis_id`（随机 UUID）；`event_id` 仅存储未入唯一键 |
| 边缘上报 | `AiDiagnosisService.ingestEdgeReport` | `diagnosisId` 取请求值或随机 UUID，无 `event_id` 查重 |
| 反馈 | `AiMysqlRecordWriter.UPSERT_FEEDBACK_SQL` | 唯一键 = `feedback_id`（随机 UUID）；`diagnosis_id` 未入唯一键 |
| 案例物化 | `AiMysqlRecordWriter.UPSERT_CASE_SQL` | 唯一键 = `case_id`（随机 UUID）；`source_feedback_id` 未入唯一键 |
| 规则草稿 | `AiRuleDraftGenerationService.generateDraftIfEligible` | 应用层 `findAll()` 去重，非 DB 唯一约束（TOCTOU 竞态） |
| Outbox 双写 | `AiMysqlWriteOutboxRepository` / `AiMysqlRecordWriter` | **已落地**：`dead_letter` 字段 + `MAX_RETRY_COUNT=5` + `record_key` upsert |
| 案例物化重试队列 | `AiCaseMaterializationTask` / `requeueCaseTask` | **缺上限**：`retryCount+1` 无 MAX、无 `dead_letter` 标记，会无限重试 |

## 5 条检查项（每条绑定因果链）
1. **幂等键缺失/用错字段**：写路径唯一键是否用业务幂等键（`deviceId+eventId+sceneType` / `diagnosisId` / `feedbackId` 的业务语义），还是用每次调用生成的随机 UUID（使 `ON DUPLICATE KEY UPDATE` 去重失效）。后果链：同一事件重复落库 → 案例库污染 → AI 训练样本重复 → 规则草案重复采纳。
2. **重复上报/双写**：同一事件是否被多条生产路径（EMQX webhook + 消息转发、边缘上报 + 云端诊断）写入多次，且无去重策略。
3. **重复反馈/物化**：`feedback` / `materializeCase` 是否有幂等防重（`source_feedback_id` 唯一约束），同一输入重复触发是否产生多份案例。
4. **重试队列终止条件**：Outbox（已落地 `MAX_RETRY_COUNT=5` + `dead_letter`）与案例物化重试队列（缺上限）是否都有终止条件，防止无限重放。后果链：无限重试 → 队列积压 → 资源耗尽 + 永久性脏数据。
5. **异步丢失窗口**：异步执行（LLM refine 队列满拒绝、案例物化入队失败、回填失败、超时）是否静默丢数据，是否可统计/可告警。

## 执行门禁（硬性）
1. 委托 `consistency-analyzer` Agent（read-only），回传格式：`结论 / 证据 / 改动建议 / 阻塞项`
2. 输出矩阵（锚定文件:行）：`链路 | 写路径 | 幂等键 | DB 唯一约束 | 缺口 | 后果`
3. 末尾必须给：verdict + 缺失/用错字段的幂等键清单 + 建议唯一键 + 落库约束建议（Flyway）+ 重试队列无上限清单

## 输出模板
| 链路 | 写路径(文件:行) | 幂等键 | DB 唯一约束 | 缺口 | 后果 |
|---|---|---|---|---|---|
| ... | ... | ... | ... | ... | ... |

末尾：`findings 总数 / verdict(通过|有条件通过|不通过) / 缺失幂等键清单 / 重试队列无上限清单`。

## 验收口径
- 活跃链路（AI 诊断 / 边缘上报 / 反馈 / 案例物化）任一业务幂等键缺失或用随机 UUID = P0，阻断发布
- 重试队列（Outbox + 案例物化）必须有终止条件（`MAX_RETRY_COUNT` + `dead_letter`），缺任一 = P0
- 重复生产路径必须显式声明去重策略（幂等键或唯一约束），无声明 = 不通过
- 数据库唯一约束改动只建议走 `aiot-db-migrator` 的 Flyway，不得建议手改

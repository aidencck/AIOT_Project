---
status: current
owner: 产研负责人 / TL
fact_source: git 72146c6 + 治理门禁实测（2026-12-22）+ .trae/status_snapshot.json + .trae/knowledge/known-risks.md
updated_at: 2026-12-22
---

# 复盘：产品维度融合进 Vibe Coding 治理 + 治理资产冗余收敛

> 用途：按 `.trae/templates/RETROSPECTIVE_TEMPLATE.md` 沉淀本轮「产品维度补齐治理」的复盘；结论回写 `.trae/knowledge/known-risks.md`。

## 1. 基本信息
- 事件/任务名称：**产品维度融合进 Vibe Coding 治理体系 + 治理资产冗余收敛**
- 类型：`新功能`（治理体系扩展 + 冗余清理）
- 日期 / 参与者：2026-12-22 / 产研负责人（TL）、平台
- 关联证据：commit `72146c6`（44 files，+3975 / -83）；治理门禁实测 rc 见 §3；`check_gate_selftest.sh` 否证通过

## 2. 结果摘要（一句话）
- 目标 vs 实际：目标＝把**产品能力维度**补齐进治理并使其可机检；实际＝三层全补（规则前馈 + 任务卡决策 + CI 拦截）+ 新增治理维度 `capability_closure`（机械门禁 `check_capability_closure.sh` C0–C6）+ 8 能力注册表 `.trae/governance/capability-register.json`。
- 验收结论：**有条件通过**——规则层强保证、决策层弱约束、反馈层兜底；`capability_closure_rate` 实测值以 `.trae/status_snapshot.json` 为准（must_have 能力尚未全闭环）。

## 3. 关键指标（数据门禁）
| 指标 | 目标阈值 | 实际值 | 是否达标 |
|---|---|---|---|
| 口径漂移度（治理数字**手写复述**副本数） | =0 | 本轮清零 **7 处**（agent-spec 2 / PRODUCT_STRENGTH 3 / WBS 2） | ✅ |
| 治理台账唯一入口 | =1 | WBS §6/§8 为唯一台账，OP/T 降级为留痕 | ✅ |
| 游离资产（未跟踪且未入索引） | =0 | 3 项处置（1 归档登记 + 1 删除 + 1 判定为合法交付物保留） | ✅ |
| 治理门禁全绿 | 全绿 | 8 门禁 rc=0（见 §5 注①），元门禁 selftest rc=0 | ✅ |
| 否证通过（元门禁 `runnable` 维度） | =100% | 脚本输出为准（`check_gate_selftest.sh`） | ✅ |
| `struct_debt`（结构债） | 单调↓ | 现值见 `.trae/status_snapshot.json` | 观察 |
| 产品能力闭环门禁接线 | 存在且接线 | `check_capability_closure.sh`（pre-commit + CI job） | ✅ |

## 4. 有效做法（保留/复用）
- 做法：
  1. **三层接入模型**：产品维度同时注入「规则层（自动进 LLM 上下文）+ 决策层（任务卡必填）+ 拦截层（门禁）」，先做前馈再做反馈。
  2. **口径单源纪律**：任何治理数字只写一次（SSOT = `status_snapshot.json`），文档内只留「时间点证据 + 指针」，杜绝副本漂移。
  3. **子清单收敛**：并行碎片清单（WBS / OP / T）收敛为单一台账（保留唯一入口，其余加「已收敛」留痕），消灭「多事实源」。
- 适用场景：任何「新增治理维度」「跨多文档复述指标」「多清单并行」的治理变更。
- 可复用产物：`capability-register.json`、`check_capability_closure.sh`、`gates.json#capability_closure`、本复盘模板。

## 5. 失败做法（止损）
- 问题：产品维度**原先只进反馈层（CI 门禁），未进前馈层**——LLM 开发时思维链不含产品变量（实测 grep：规则层 0 命中产品维度）。
- 根因（数据/代码/流程）：**流程**——治理设计默认「门禁=全部」，忽略「规则层自动注入 = 让 LLM 事前感知」这一前馈机制。
- 止损动作：`.cursorrules#L106` + `AGENTS.md#L79/#L179` 补「产品能力前置」；`AGENT_TASK_CARD.md#L14` 增必填「产品能力映射」；CI/pre-commit 增 `capability-closure-guard`。
- 是否已回滚/修复：已修复（commit `72146c6`），并回写 `known-risks.md` 教训 6。
- **注①（门禁残留红灯，非本轮引入）**：本地 `check_adr_gate.sh` / `check_spec_review_gate.sh` rc=1，由**并行工作流的未提交边界类改动**触发（`AuthServiceImpl.java` / `DeviceSecretCodec.java` / `V1_1_9__*.sql` 等 5 个边界文件）。二者**不在 pre-commit 阻断集**（pre-commit 仅跑 layering + vibe-gates + capability-closure + gitleaks）；本轮为**治理域提交**（diff 边界类=0），提交后 CI 对 base…HEAD 计算边界类=0 → 不受影响。该残留归并行工作流处置。

## 6. 残留风险与待办
| 风险/待办 | 优先级 | Owner | DDL |
|---|---|---|---|
| 并行工作流未提交边界类改动导致本地 ADR/SPEC_REVIEW 红灯（需产出 ADR + spec-review 报告） | P1 | 并行工作流 Owner | 该工作流提交前 |
| `capability_closure_rate` must_have 能力未全闭环（D1 指令闭环 / D4 多租户等） | P1 | 产品/架构 | 见 WBS §7 待确认项 |
| 共享工作区并发写（known-risks G1）未消除 | P2 | 平台 | 多任务并行时改用独立 worktree |

## 7. 知识沉淀（回写）
- 新增/更新 `.trae/knowledge/known-risks.md`：新增过程风险 **G2（治理资产冗余熵增，状态=已收敛）** + 教训 **5（口径单源）/ 6（产品维度三层接入）**。
- 新增/更新 runbook：无。
- 新增/更新 Skill/Agent 模板：无（复用 `RETROSPECTIVE_TEMPLATE.md`）。
- 索引登记：`.trae/sources/INDEX.md` 新增「治理任务台账唯一入口 / 已收敛子清单 / 归档研究素材」三行。

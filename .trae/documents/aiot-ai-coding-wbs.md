---
status: draft
owner: 产研负责人
fact_source: 代码实测（446 Java / 17 SQL / 15 Vue）+ .trae/knowledge/*
updated_at: 2026-12-22
depends_on:
  - .trae/knowledge/architecture-map.md
  - .trae/knowledge/known-risks.md
  - .trae/agents/vibe-ops-master.md
  - docs/tasks/ARCHITECTURE_CORE_MODULES_TASK_BOARD.md
---

# AIoT AI Coding 体系优化 + 结构缺口修复 WBS

> 本 WBS 覆盖两件事：**① 优化 AI coding 治理体系（`.trae` 层）** 使修复可被执行且不回退；**② 落地结构完整性评审（上一轮 D1–D8）**。
> 每条任务标注 `前置依赖 / 耦合点 / 冲突预警 / 硬门禁 / 回滚`，拓扑顺序固定，禁止跳批执行。
> **治理任务台账唯一入口**：本文件是治理任务（W0–W9 批次 + D1–D8 结构缺口 + OP/T 子清单）的**合并验收台账**——子清单 `aiot-vibe-best-practices-tasklist.md`(OP-1~OP-11) 与 `aiot-agent-spec-remediation-tasklist.md`(T1~T8) 已全部收敛至此（§6 验收总表 + §8 变更记录），子清单仅保留**变更留痕**，不再作为独立事实源。

**目录**

1. [界定与根因](#0-界定与根因)
2. [优化目标与新增硬门禁](#1-优化目标与新增硬门禁)
3. [耦合关系分析](#2-耦合关系分析)
4. [WBS 逐条](#3-wbs-逐条)
5. [拓扑执行批次（禁止跳批）](#4-拓扑执行批次禁止跳批)
6. [一致性保障机制（防"前后修复不一致"）](#5-一致性保障机制防前后修复不一致)
7. [验收总表](#6-验收总表)
8. [待确认项（需负责人决策后冻结）](#7-待确认项需负责人决策后冻结)
9. [变更记录](#8-变更记录)

---

## 0. 界定与根因

### 0.1 「AI coding 体系」= 本仓库 `.trae` 治理层

| 资产 | 现状 | 位置 |
|---|---|---|
| Agent | 7 个（5 read-only 分析 + prototype-designer + vibe-ops-master 编排） | [.trae/agents/](file:///Users/aiden/Projects/AIOT-java/.trae/agents) |
| Skill | 9 个项目专属 | [.trae/skills/](file:///Users/aiden/Projects/AIOT-java/.trae/skills) |
| Checklist | 4 个（MCP/性能/发布回滚/Skill 范围） | [.trae/checklists/](file:///Users/aiden/Projects/AIOT-java/.trae/checklists) |
| Knowledge SSOT | 2 个（架构地图 / 风险库） | [.trae/knowledge/](file:///Users/aiden/Projects/AIOT-java/.trae/knowledge) |
| 状态快照 | 1 个（`status_snapshot.json`） | [.trae/status_snapshot.json](file:///Users/aiden/Projects/AIOT-java/.trae/status_snapshot.json) |
| 编排脑 | L0 感知→L4 沉淀 五层 | [vibe-ops-master.md](file:///Users/aiden/Projects/AIOT-java/.trae/agents/vibe-ops-master.md) |

### 0.2 根因诊断：为什么会出现「前后修复不一致」

| # | 根因 | 实证 | 后果 |
|---|---|---|---|
| G1 | **多事实源并存且互相漂移** | 架构地图称 auth-service=账号/JWT，实际账号在 home-service（D2）；PROJECT_STATUS 称已设计 `tenant` 表，16 表中无（D4）；README 称 rule-engine 为"骨架"，实际 80 文件（D7） | AI 按旧文档修 → 与代码冲突 → 回退 |
| G2 | **防漂移门禁只覆盖"端口"一个维度** | [RELEASE_ROLLBACK_LOOP.md](file:///Users/aiden/Projects/AIOT-java/.trae/checklists/RELEASE_ROLLBACK_LOOP.md#L78-L85) 的 `AIOT-GEN: port-table` + CI `service-registry-guard` 只校验端口，**不校验服务职责/文档状态** | 职责漂移无门禁拦截 |
| G3 | **跨服务边界决策无留痕（无 ADR）** | D2/D3 归属问题在文档/代码里各说各话，无决策记录 | 后续任务反复推翻前序决策 |
| G4 | **契约测试仅覆盖 2 处** | 仅 `aiot-auth-service`/`aiot-home-service` 的 `test/resources/contracts/*.json` | 边界服务 DTO/路由变更无回归锁 |

**结论**：先修治理体系（W0），再动结构（W2）；否则每轮修复都会被下一轮按旧 SSOT 回退。

### 0.3 根因拆解（机制级，supersede §0.2 的表层 4 症状）

> §0.2 的 G1–G4 是**症状**（多事实源漂移 / 门禁单维 / 无 ADR / 契约薄）。本节下钻到**机制级根因**——即"为什么会持续产生这些症状"。

**总根因 R0：治理体系的「机械可判定性」只覆盖 1/N 个托管事实维度。**

| 状态 | 维度 | 机械化链路 | 判定信号 |
|---|---|---|---|
| ✅ 已机械化的唯一 1 维 | **端口** | `services.json` → `gen_topology.py` → `AIOT-GEN: port-table` 标记 → `service::guard` / CI `service-registry-guard` | 漂移即 RC=1 |
| ❌ 未机械化（N 维） | 服务职责 / 成熟度 / 文档状态 / 跨服务契约 / 结构债 / 风险状态 / AI 业务 SLI | 全靠**人肉维护 + 文档声明** | **无信号 · 无门禁 · 无度量** |

**R0 分解为 4 个机制级根因（每条带实测证据）：**

| 根因 | 机制 | 实测证据 | 后果 |
|---|---|---|---|
| **M1 无生成器** | 托管事实缺"单一生成器"，多副本靠手写 | 端口有生成器；**成熟度无生成器**——同一 `rule-engine` 成熟度三源互斥：[architecture-map.md#L13](file:///Users/aiden/Projects/AIOT-java/.trae/knowledge/architecture-map.md#L13)=「稳定」/ [README.md#L31](file:///Users/aiden/Projects/AIOT-java/README.md#L31)=「骨架阶段」/ [AGENTS.md](file:///Users/aiden/Projects/AIOT-java/AGENTS.md)=「可运行待产品化」 | 漂移**无信号**（无法自动发现不一致） |
| **M2 无谓词** | 治理产出是"计划文档"而非"可判定谓词" | WBS 的 W0.2–W0.5 交付物 **0/4 存在**：`check_code_doc_drift.sh` MISSING / `docs/adr/` MISSING / 契约锁仅 4 个（2/8 服务）/ `struct_debt=None` | 写完文档即"完成感"，**CI 不拦截** |
| **M3 无度量载体** | 提升所需输入无采集器 | `status_snapshot.struct_debt=None`；AI 业务 SLI 5 项 **4 项无阈值 + "规则采纳率"无 Counter**（[PERF_INDICATORS.md#L152-L175](file:///Users/aiden/Projects/AIOT-java/.trae/checklists/PERF_INDICATORS.md#L152-L175)） | L4「度量单调上升」**无输入** |
| **M4 流程颠倒** | 「文档先行」而非「门禁先行」 | 三份文档（本 WBS / [tasklist](file:///Users/aiden/Projects/AIOT-java/.trae/documents/aiot-vibe-best-practices-tasklist.md) / [roadmap](file:///Users/aiden/Projects/AIOT-java/.trae/documents/aiot-full-roadmap-plan.md)）已把维度铺全，**落地 0**；无人为"计划 → 门禁"设验收 | 每轮补文档、不补门禁，**漂移复发** |

**新增北极星（配套原 `struct_debt`）：**

```
governance_landing_ratio = 已机械化托管维度数 / 已声明托管维度数
当前 = 1/7 ≈ 0.14   →  目标 = 7/7 = 1.0
```

> 与 `struct_debt` 的区别：`struct_debt` 度量**业务结构债**，`governance_landing_ratio` 度量**治理体系自身的落地度**（防 M4 复发）。

---

## 1. 优化目标与新增硬门禁

| 目标 | 度量 | 门禁 |
|---|---|---|
| O1 单一事实源 100% 一致 | 漂移项 = 0 | 新增 **DRIFT_GATE**（W0.2） |
| O2 跨服务边界变更必留痕 | 边界类 PR ADR 覆盖率 = 100% | 新增 **ADR_REQUIRED**（W0.3） |
| O3 边界服务契约冻结 | 契约测试绿 | 新增 **CONTRACT_LOCK**（W0.4） |
| O4 结构债可见 | `struct_debt` 计数单调下降 | status_snapshot 扩展（W0.5） |
| O5 修复不回退 | 每 PR 过 DRIFT_GATE + CONTRACT_LOCK | 并入 CI（W0.2） |

---

## 2. 耦合关系分析

### 2.1 依赖 DAG（硬前置，箭头 = 必须先完成）

```mermaid
flowchart TD
    W0["W0 地基<br/>SSOT/漂移门禁/ADR/契约/风险入册"]
    W11["W1.1 ADR-001<br/>auth↔home 账号域"]
    W12["W1.2 ADR-002<br/>shadow 归属"]
    W20["W2.0 事件契约冻结 (ack/telemetry)"]
    W21["W2.1 shadow 归位 (D3)"]
    W22["W2.2 指令下发链路 (D1)"]
    W23["W2.3 遥测持久化+事件分流 (D5)"]
    W24["W2.4 多租户 (D4)"]
    W31["W3.1 前端测试补齐 (D6)"]
    W32["W3.2 缺失模块补齐 (D8)"]
    W41["W4.1 文档对齐 (D7)"]
    W42["W4.2 风险回写 + 快照重生成"]
    W43["W4.3 Wiki 同步"]

    W0 --> W11
    W0 --> W12
    W0 --> W20
    W12 --> W21
    W20 --> W22
    W21 --> W22
    W20 --> W23
    W21 --> W24
    W22 --> W24
    W23 --> W24
    W24 --> W31
    W23 --> W31
    W24 --> W32
    W11 --> W41
    W21 --> W41
    W22 --> W41
    W23 --> W41
    W24 --> W41
    W41 --> W42
    W42 --> W43
```

> **DAG 渲染验证**：`@mermaid-js/mermaid-cli@11` 渲染通过（退出码 0，SVG 33.9KB，**13 节点 / 20 边**）；拓扑校验**无环**，节点与边集合与本节 mmd **完全一致**（渲染忠实，无静默丢弃）。

### 2.2 耦合矩阵（任务 × 受影响资产）

| 任务 | 服务 | DB(库/表) | 契约/事件 | 路由 | 前端 | SSOT 文档 |
|---|---|---|---|---|---|---|
| W0.1–W0.5 | 全部（只读） | — | — | — | — | architecture-map / known-risks / README |
| W1.1 | auth / home | aiot_home: `user_info` | `user-login-*.json` | `/api/v1/users/**` | — | architecture-map |
| W1.2 | shadow / device | — | 影子事件 | — | — | architecture-map |
| W2.0 | device / data-parser / rule-engine | — | **冻结 ack/telemetry 事件 schema** | — | — | architecture-map / edge/contracts |
| W2.1 | shadow / device | — | `aiot:shadow:*` | — | — | architecture-map |
| W2.2 | device / gateway | aiot_cloud: 新 `device_command*` | downlink 事件 + ack 契约 | `/api/v1/devices/**` | AdminDevicesView | README/API 文档 |
| W2.3 | data-parser / rule-engine | aiot_cloud: 时序表 | `aiot:stream:telemetry`（新流） | — | — | architecture-map |
| W2.4 | 全部 | **全部 16 表 + 新增** | JWT claim + Redis key 前缀 | 全部路由 | 全部视图 | 全部 |
| W3.1 | — | — | API 契约 | — | 12 视图 | — |
| W3.2 | 新增服务 | 新增表 | 新增契约 | 新增路由 | 新增视图 | architecture-map |
| W4.x | — | — | — | — | — | 全部 |

### 2.3 冲突预警（同文件/同表被多任务触碰 → 必须串行或先冻结）

| 冲突点 | 涉及任务 | 处置 |
|---|---|---|
| `aiot-device-service`（DeviceShadow* / Device*） | W2.1、W2.2、W2.4 | 严格串行：W2.1→W2.2→W2.4 |
| `aiot:stream:device-event` 事件语义 | W2.0、W2.2(ack)、W2.3(分流) | **先由 W2.0 冻结事件契约**，W2.2/W2.3 再并行落地 |
| `aiot_home` 库 `user_info` | W1.1、W2.4 | W1.1 决策先行，W2.4 统一加 `tenant_id` |
| 全部 16 张表 | W2.4 单点 | 多租户一把设计到位，禁止分批加列（防前后不一致） |
| Gateway 路由 | W1.1、W2.2、W2.4 | 路由变更集中在各任务内一次改完，禁止跨任务残留 |

> 单服务单 PR 是 vibe-ops-master L1 门禁；W2.4(D4)/W1.1(D2) 为跨服务改造，**必须拆子任务**（每子任务单服务单 PR）。

---

## 3. WBS 逐条

### 批次 W0 — 地基（先决条件，全部前置为无）

| ID | 任务 | 来源 | 前置 | 耦合点 | 交付物 | 硬门禁（DoD） | 回滚 |
|---|---|---|---|---|---|---|---|
| **W0.1** | SSOT 去重与冻结：为 4 类事实指定唯一定位并加顶部指针 | G1 | — | 全部文档 | ① SSOT 清单表（端口→[services.json](file:///Users/aiden/Projects/AIOT-java/scripts/lib/services.json)；职责→architecture-map；风险→known-risks；结构状态→status_snapshot）；② 各文档顶部"事实源：xxx"指针 | 文档内无第二处重复定义托管事实 | 纯文档，git revert |
| **W0.2** | 漂移门禁：`scripts/check_code_doc_drift.sh` + CI job，**复用 AIOT-GEN 标记模式** | G2 | W0.1 | CI / 全文档 | 脚本 + `<!-- AIOT-GEN: service-table -->` 块 + CI job `doc-code-drift-guard` | ① 端口/服务表/README 状态列漂移=0；② **DAG 渲染门禁**：`mmdc` 渲染成功 + 边集合 diff 一致 + 拓扑无环；③ 退出码非 0 阻断；④ 复用现有 `service-registry-guard` 模式不另造轮子 | 移除 CI job |
| **W0.3** | ADR 机制：新建 `docs/adr/`（拟建）+ 模板 + 强制规则 | G3 | W0.1 | 边界类 PR | `docs/adr/0000-template.md` + 规则写入 `.trae/checklists/` | 跨服务边界变更缺 ADR 时 CI 拒绝 | 纯文档 |
| **W0.4** | 契约锁：把 `test/resources/contracts/*.json` 扩为边界服务 API 契约回归套件 | G4 | W0.1 | 边界服务 DTO/路由 | 契约用例 + 断言脚本 | 边界服务 DTO/路由变更未同步契约 → 测试红 | 移除套件 |
| **W0.5** | 风险入册：D1–D8 注册为 `known-risks` R6–R13；快照加 `struct_debt` | G1 | W0.1 | known-risks / status_snapshot | known-risks 新增 8 条（含证据/门禁/状态） + snapshot 字段 | 每条含「风险/证据/止损/状态」四要素；`struct_debt` 可被 [gen_status_snapshot.sh](file:///Users/aiden/Projects/AIOT-java/scripts/gen_status_snapshot.sh) 生成 | 文档 revert |
| **W0.6** | **门禁先行规则**（治 M2/M4 复发，§5.4①） | M2/M4 | W0.1 | `.cursorrules` / checklist | `.trae/checklists/GATE_FIRST.md` + `.cursorrules` 规则行 | 治理类 PR 缺「谓词+门禁脚本+度量字段」三件套 → CI 拒绝 | 纯文档，git revert |

**W0 责任**：`project-doc-agent`（W0.1/W0.5）+ `general_purpose_task`（W0.2/W0.3/W0.4/W0.6）
**W0 禁区**：不改任何业务代码，不动 `aiot-*/src/main`。

---

### 批次 W1 — 边界裁决（只出 ADR，不改码）

| ID | 任务 | 来源 | 前置 | 耦合点 | 交付物 | 硬门禁（DoD） | 回滚 |
|---|---|---|---|---|---|---|---|
| **W1.1** | **ADR-001：auth↔home 账号域归属** | D2 | W0.3 | `user_info`(aiot_home)、`/api/v1/users/**`、user-login 契约 | ADR 文档，二选一：**(A)** 账号迁 auth-service（跨库迁移）/ **(B)** auth-service 更名"设备接入鉴权"+架构地图同步 | ① 明确 8 服务职责表新版本；② 列影响面（表/路由/契约/前端）；③ 给出选定方案 + 迁移子任务拆分 | ADR 可被新 ADR 取代并留链 |
| **W1.2** | **ADR-002：shadow-service 归属** | D3 | W0.3 | 影子状态机现位于 device-service | ADR 文档，二选一：**(A)** 影子逻辑迁 shadow-service / **(B)** shadow-service 更名"shadow-audit" | ① 明确 name↔responsibility 一一对应；② 标注 D1 指令链路的承载服务 | 同上 |

**W1 责任**：`system-boundary-analyzer`（出七维证据）+ `architecture-architect`（出 ADR）
**W1 并行**：W1.1 与 W1.2 可并行（互不依赖）。
**W1 禁区**：不改码；决策必须由用户/负责人确认后冻结。

---

### 批次 W2 — 结构修复（依赖 W1 决策冻结）

| ID | 任务 | 来源 | 前置 | 交付物 | 硬门禁（DoD） | 回滚 |
|---|---|---|---|---|---|---|
| **W2.0** | **事件契约冻结**：ack + telemetry 事件 schema 定稿（W2.2/W2.3 共用底座） | D1+D5 | W0.4 | 冻结的事件契约（ack / telemetry schema） | ① 契约测试绿；② W2.2/W2.3 双下游确认无歧义 | 契约版本回退 |
| **W2.1** | shadow 归位（按 ADR-002 执行） | D3 | W1.2 | 代码迁移 或 更名 + 架构地图同步 | ① 影子读/写/审计职责单一落点；② `aiotctl test shadow` 绿；③ 契约测试绿 | 单服务回滚脚本 |
| **W2.2** | **指令下发链路**：desired→downlink→ack→影子收敛 | D1 | W2.0 + W2.1 | ① `CommandReq/Resp` 激活（去死代码）；② 新 `device_command` 表（Flyway）；③ downlink+ack 契约；④ downlink 事件；⑤ 端到端 IT | ① 端到端 IT 绿：desired 变更→下发→设备 ack→`delta=0`；② 超时/失败可观测（指标+告警）；③ schema 校验通过 | 开关关闭 downlink + 回滚表迁移 |
| **W2.3** | 遥测持久化 + **事件分流** | D5 | W2.0 | ① 消费 W2.0 冻结的 ack 事件契约；② 遥测独立流 `aiot:stream:telemetry`；③ 时序表（Flyway）+ 写入服务；④ rule-engine 按 type 分流 | ① `device-event` 不再混入遥测；② 遥测落库 + 可查；③ 压测 `assert_perf_gate.py` status=passed；④ XTRIM 不影响已落库数据 | 关闭遥测写入 + 回滚表 |
| **W2.4** | 多租户（横向，**最后做**） | D4 | W2.1+W2.2+W2.3（表结构稳定） | ① `tenant` 表 + 全部表加 `tenant_id`（**一次性设计**）；② JWT 带 tenant claim；③ Redis key 前缀；④ 网关租户隔离；⑤ 前端透传 | ① 跨租户数据越权测试=0；② 迁移脚本一次到位（禁分批加列）；③ 全量回归绿 | 迁移 down + 回滚 |
| **W2.5** | **AI 业务 SLI 标定**（B 层产品能力，治 M3） | 完整性评审 G6 | W0.1 | ① 补「规则采纳率」Counter（`aiot.ai.rule.adopted.total`）；② 5 项 SLI 阈值标定（由 `evaluate_ai_chain_quality.py` 产基线）；③ 告警规则入 `monitoring/prometheus` | ① 5 项 SLI 全部可采集（Prometheus query 有数据）；② 阈值非空且配告警；③ `PERF_INDICATORS` 指标 11 从观察项升格硬门禁 | 移除 Counter + 回滚告警规则 |

**W2 责任**：`backend-architect`（执行）+ `consistency-analyzer`（幂等/一致性证据）+ `test-coverage-analyzer`（补 P0 用例）
**W2 约束**：DB 变更**只走** [aiot-db-migrator](file:///Users/aiden/Projects/AIOT-java/aiot-db-migrator) Flyway；AI 诊断结果**必过** `AiSchemaValidator`；单服务单 PR，跨 3 服务拆子任务。

---

### 批次 W3 — 质量补齐（依赖 W2 契约冻结）

| ID | 任务 | 来源 | 前置 | 交付物 | 硬门禁（DoD） | 回滚 |
|---|---|---|---|---|---|---|
| **W3.1** | 前端测试补齐 | D6 | W2.4（API 契约冻结） | 12 视图组件测试 | ① 12 视图 ≥60% 行覆盖；② 纳入 CI `frontend-build` 硬门禁 | 降级为 warning |
| **W3.2** | 缺失模块补齐（**可选，视经营**） | D8 | W2.4 | 告警通知服务 / 时序查询 BFF（二选一或都不做） | ① 新增服务有 Helm+Compose+启动类；② 边界七维评估通过 | 不交付即无影响 |

**W3 责任**：`frontend-architect`（W3.1）+ `system-boundary-analyzer`（W3.2 边界评估）

---

### 批次 W4 — 固化回写（收口，防漂移复发）

| ID | 任务 | 来源 | 前置 | 交付物 | 硬门禁（DoD） | 回滚 |
|---|---|---|---|---|---|---|
| **W4.1** | 文档对齐 | D7 | W1–W2 全部 | README 状态列 / PROJECT_STATUS / [pom.xml](file:///Users/aiden/Projects/AIOT-java/pom.xml) 层级注释与代码一致 | ① `check_code_doc_drift.sh` 全绿；② 无"已设计 tenant/骨架阶段"类失实表述 | git revert |
| **W4.2** | 风险回写 + 快照重生成 | — | W4.1 | known-risks 状态列更新 + `gen_status_snapshot.sh` | R6–R13 状态与实际一致；`struct_debt` 单调下降 | revert |
| **W4.3** | Wiki 同步 | — | W4.2 | `sync_wiki.sh` 执行 + project-doc-agent 校验 | Wiki 与 docs 一致；质量门禁 F≥3 且 S≥2 | revert |

**W4 责任**：`project-doc-agent` + `general_purpose_task`

---

## 4. 拓扑执行批次（禁止跳批）

| 批次 | 任务 | 并行性 | 出口条件 |
|---|---|---|---|
| Batch 0 | W0.1 → W0.2/W0.3/W0.4/W0.5 | W0.2–W0.5 可并行，W0.1 先行 | DRIFT_GATE + MERMAID_GATE + ADR + CONTRACT_LOCK 可用 |
| Batch 1 | W1.1 ∥ W1.2 | 并行 | 两份 ADR 获负责人确认冻结 |
| Batch 2 | W2.0 ∥ W2.1 | 并行 | 事件契约冻结 + 影子职责单点 + `test shadow` 绿 |
| Batch 3 | W2.2 ∥ W2.3 | 并行（共用 W2.0 冻结契约） | 指令闭环 IT 绿 + 遥测落库 |
| Batch 4 | W2.4 | 单（横向） | 租户隔离测试=0 越权 + 全量回归绿 |
| Batch 5 | W3.1 ∥ W3.2 | 并行 | 前端覆盖达标 |
| Batch 6 | W4.1 → W4.2 → W4.3 | 串行 | DRIFT_GATE 全绿 + Wiki 同步 |

---

## 5. 一致性保障机制（防"前后修复不一致"）

### 5.1 每个任务的强制收口动作（三件套）

1. **过门禁**：DRIFT_GATE + CONTRACT_LOCK + 该任务自带 DoD 全绿。
2. **更 SSOT**：改动若触及托管事实，必须更新对应 SSOT 单点（不得在第二处重复描述）。
3. **影响面回扫**：按 §2.2 耦合矩阵，改 A 必查同行的 B/C/D 是否需同步。

### 5.2 变更影响清单规则（可编程）

| 改这里 | 必查这里 |
|---|---|
| 服务职责 | architecture-map §1 + README 状态列 + services.json |
| 路由 | Gateway `application.yml` + 前端 `api/*.ts` + 契约测试 |
| DB 表 | aiot-db-migrator Flyway + 实体/Repository + 契约 |
| 事件/DTO | `edge/contracts/*.schema.json` + 所有消费者 + 契约套件 |
| 端口 | services.json（经 AIOT-GEN 生成，禁手改） |

### 5.3 体系自我加强（vibe-ops-master L4）

- 每轮闭环后套 [RETROSPECTIVE_TEMPLATE.md](file:///Users/aiden/Projects/AIOT-java/.trae/templates/RETROSPECTIVE_TEMPLATE.md) 复盘。
- 同类门禁漏检 ≥2 次 → 迭代 `scripts/check_code_doc_drift.sh`（W0.2 交付物）或对应 Agent 定义。
- 每任务用 [AGENT_TASK_CARD.md](file:///Users/aiden/Projects/AIOT-java/.trae/templates/AGENT_TASK_CARD.md) 建卡，字段齐 DoD/禁区/验收。

### 5.4 体系自我提升机制（治 M2/M3/M4 复发，**新增**）

> §5.3 是"人工复盘驱动"，本轮升级为**机械可判定驱动的提升闭环**——把"提升"本身变成有输入、有触发器、有门禁的机械过程。

| 机制 | 治哪个根因 | 落点 | 硬门禁 |
|---|---|---|---|
| **① 门禁先行规则** | M2 / M4 | 新增 `.trae/checklists/GATE_FIRST.md` + 规则写入 [.cursorrules](file:///Users/aiden/Projects/AIOT-java/.cursorrules)：任何"托管事实"的治理变更，必须先产出 ①可判定谓词 ②门禁脚本指针 ③度量字段；三者齐才允许合并 | 治理类 PR 缺三件套 → CI 拒绝 |
| **② 度量载体** | M3 | `gen_status_snapshot.sh` 扩展产出 `struct_debt` + `governance_landing_ratio`；`vibe_metrics.sh` 纳入序列 + `--assert` 断言不劣化 | 两指标可采集且趋势上升 |
| **③ 门禁迭代触发器** | M2 | `vibe_metrics.sh` 交付健康劣化信号（阻断集）→ 触发 `RETROSPECTIVE_TEMPLATE` 复盘 → 迭代门禁脚本；治理观察项劣化同样开卡（非阻断） | 阻断集劣化即开卡（不可静默） |
| **④ 落地度北极星（降级为报告）** | M4 | `governance_landing_ratio` 由 `gen_status_snapshot.sh` 采集，仅入 `vibe_metrics.sh --assert` **观察集**（报告），**不再纳入 [check_vibe_l5.sh](file:///Users/aiden/Projects/AIOT-java/scripts/check_vibe_l5.sh) 定级判据**（原 P11 已移除，堵 Goodhart 自指） | 治理自指指标不阻断产品交付 |

**提升闭环（每轮自动收紧，无需人留触发）：**

```
度量采集(vibe_metrics) ──劣化──> 开卡(AGENT_TASK_CARD) ──修复──> 迭代门禁脚本 ──> 复采验证
      ▲                                                                              │
      └──────────────────── governance_landing_ratio 单调上升 ◄──────────────────────┘
```

> 判定：**只要 `governance_landing_ratio` 单调上升且 `struct_debt` 单调下降，体系即在自我提升**；任一停滞 → `vibe_metrics.sh --assert` 记入**观察集**并开卡复盘（**不阻断产品交付**——三层解耦：产品门禁阻断、治理指标降级为报告）。

---

## 6. 验收总表

> **落地状态列**为实测（`2026-12-22`，全量治理门禁脚本全绿；**门禁清单与计数 SSOT = `AGENTS.md §9` / `.trae/governance/gates.json`，禁手写复述**）：✅=交付物存在且门禁实跑通过；⚠️=部分（脚本/承载在，判据未归零）；❌=MISSING/未启动。
> **治理度量实测值唯一来源 = [status_snapshot.json](file:///Users/aiden/Projects/AIOT-java/.trae/status_snapshot.json)**（由 `gen_status_snapshot.sh` 生成，端侧禁手写复述）；本文档只记录**时间点证据**，当前值以快照为准。落地计数见下表（✅ 项：DRIFT_GATE / SERVICE_TABLE / SERVICE_RESPONSIBILITY / RULE_MIRROR / RISK_REGISTER / ADR_REQUIRED / GATE_FIRST / META_GATE）。

| 门禁 | 判据 | 归属批次 | 落地状态（实测） |
|---|---|---|---|
| DRIFT_GATE | 代码↔文档漂移 = 0 | W0.2 建立，W4.1 全绿 | ✅ `check_code_doc_drift.sh`（D1–D5，NO DRIFT）+ CI job `doc-code-drift-guard` |
| SERVICE_TABLE | architecture-map §1 + README 状态由 `services.json` **重写生成**（禁手改） | W8 建立 | ✅ `gen_topology.py`（AIOT-GEN `service-table`/`readme-status`）+ `gen_topology.py --check`（D1，手改即 RC=1） |
| SERVICE_RESPONSIBILITY | architecture-map §1 职责列 = `services.json.responsibility`（语义双层） | W6 建立 | ✅ `check_code_doc_drift.sh` D4（文本 + 已登记 `[gap:]` 偏差）+ CI job `doc-code-drift-guard` |
| RULE_MIRROR | `.cursorrules` 红线锚点在 `docs/*.md` 副本同现 | W7 建立 | ✅ `check_code_doc_drift.sh` D5 + CI job `doc-code-drift-guard` |
| META_GATE | 声明 `runnable=true` 维度否证通过率 = 100% | 元审计（F1）建立 | ✅ `check_gate_selftest.sh`（声明 runnable 维度否证实跑通过；计数以脚本输出为准）+ CI job `doc-code-drift-guard` |
| MERMAID_GATE | DAG 渲染成功 + 边集合一致 + 无环 + 与 §4 批次无冲突 | W0.2 建立 | ⚠️ 仅文档内验证，未落脚本 |
| ADR_REQUIRED | 边界类 PR ADR 覆盖 = 100% | W0.3 建立，W1 产出 2 份 | ✅ `docs/adr/0000-template.md` + `check_adr_gate.sh`（生效下界 `spec_review.enforce_from`）+ CI job `governance-gate-first` |
| CONTRACT_LOCK | 边界服务契约测试绿 | W0.4 建立 | ❌ 仅 4 契约（2/8 服务） |
| GATE_FIRST | 治理类 PR 带「谓词+门禁脚本+度量字段」三件套 | W0.6 建立 | ✅ `.trae/checklists/GATE_FIRST.md` + `check_gate_first.sh`（coverage=1.0，含存量豁免）+ CI job `governance-gate-first` |
| RISK_REGISTER | known-risks 状态列落受控词表 + struct_debt 与快照一致 | W6 建立 | ✅ `check_risk_register.sh`（CONSISTENT）+ CI job `doc-code-drift-guard` |
| D1 指令闭环 | desired→下发→ack→delta=0 端到端 IT 绿 | W2.2 | ❌ 未启动 |
| D3 影子归位 | 职责单点 + `test shadow` 绿 | W2.1 | ❌ 未启动 |
| D5 遥测 | 事件分流 + 落库 + perf gate passed | W2.3 | ❌ 未启动 |
| D4 多租户 | 跨租户越权=0 | W2.4 | ❌ 未启动 |
| AI_SLI | 5 项 SLI 可采集 + 阈值标定 | W2.5 | ❌ 4 项无阈值 + 1 项无 Counter |
| D6 前端 | 12 视图 ≥60% 行覆盖 | W3.1 | ⚠️ 4 测试文件（22 tests），`check_frontend_gate.sh` 绿 |
| struct_debt | 单调下降至 0 | W4.2 | ⚠️ snapshot 字段已采集（实测值见 `.trae/status_snapshot.json`），未归零 |

**治理落地度（北极星②）**：`governance_landing_ratio` = 有效机械化维度 / 已声明维度。**实测值唯一来源 = `.trae/status_snapshot.json`（`gen_status_snapshot.sh` 生成，禁手写复述）**。口径纪律：文中任何具体数值均为**时间点证据**，当前值以快照为准；此前 `0.8182（9/11）` 系分母漂移误记，属元审计命题 P1「分母漂移」的实证，现以 `gen_status_snapshot.sh` 的 `declared_ids` 冻结分母快照。
**锚点深度（F3）**：`governance_depth_ratio` = code 权重 1.0 / human 权重 0.5 加权。**实测值唯一来源同 `.trae/status_snapshot.json`**。W8 真理层收敛把 `service_table` / `maturity_status` / `service_responsibility` 三维 `anchor` 由 `human` 升为 `code`（生成器派生）。

**北极星（双指标 + 深度）**：`struct_debt`（业务结构债）↓ + `governance_landing_ratio`（治理落地度）↑ + `governance_depth_ratio`（锚点深度）↑，三者归零/归一即体系收敛。

### 6.1 治理遗留项闭环台账（L1–L6，2026-12-22 实测）

> 来源：`.cursorrules` 系统化重构后的「遗留项台账」。每条含**处置口径 / 交付物 / 落地状态（实测）**；实测口径 = 门禁脚本**连跑两轮一致** + 代码在位核验（避免并发写导致结论失真）。

| ID | 遗留项（缺口） | 处置口径 | 交付物 | 落地状态（实测） |
|---|---|---|---|---|
| **L1** | traceId 跨线程丢失（`.cursorrules` §6 不变式**纸面门禁**：声明 `TaskDecorator` 但代码 0 实现） | 修代码补齐 | [MdcTaskDecorator.java](file:///Users/aiden/Projects/AIOT-java/aiot-common/src/main/java/com/aiot/common/concurrent/MdcTaskDecorator.java) + [CrossServiceHttpExecutor](file:///Users/aiden/Projects/AIOT-java/aiot-common/src/main/java/com/aiot/common/http/CrossServiceHttpExecutor.java#L77)（裸 `supplyAsync`→`mdcAwareExecutor`）+ [AiLlmExecutorConfig](file:///Users/aiden/Projects/AIOT-java/aiot-rule-engine/src/main/java/com/aiot/rule/config/AiLlmExecutorConfig.java#L44-L45)（`setTaskDecorator`）+ 单测 | ✅ 代码在位（`mdcAwareExecutor`×2 / `setTaskDecorator`×2）· `MdcTaskDecoratorTest` 3/3 + `CrossServiceHttpExecutorBlockingTest` 5/5 绿 · `aiot-rule-engine` test-compile 绿 |
| **L2** | 规则副本无门禁（`.cursorrules ↔ docs/*.md` 多文档口径漂移） | 落 **D5** 维度 | [gates.json](file:///Users/aiden/Projects/AIOT-java/.trae/governance/gates.json) `drift.rule_mirror`（4 锚点）+ `governance_dimensions.rule_mirror`；[check_code_doc_drift.sh](file:///Users/aiden/Projects/AIOT-java/scripts/check_code_doc_drift.sh) D5；[check_gate_selftest.sh](file:///Users/aiden/Projects/AIOT-java/scripts/check_gate_selftest.sh) 否证 | ✅ `RULE_MIRROR` NO DRIFT（4 锚点/4 副本）· 否证注入→RC=1→还原 RC=0 · 治理落地度实测见 `.trae/status_snapshot.json` |
| **L3** | GitHub Wiki 未推远端 | 授权推送 | [sync_wiki.sh](file:///Users/aiden/Projects/AIOT-java/scripts/sync_wiki.sh) 执行 | ✅ `a7fd3cf..0a8c897 master -> master`（含 `PROJECT_STATUS.md` 同步） |
| **L4** | 共享工作区**并发写**（违反 `.cursorrules` §9 / AGENTS §7 worktree 隔离） | 仅记录风险 | [known-risks.md](file:///Users/aiden/Projects/AIOT-java/.trae/knowledge/known-risks.md) 观测项 **G1** | ✅ 已入册（3 条硬证据：同文件两次读内容不一致 / 半应用写入 / 非本任务 M 文件） |
| **L5** | 全量门禁回归 + 度量复采 | 两轮一致 | 6+ 门禁脚本 + `gen_status_snapshot.sh` + `vibe_metrics.sh` | ✅ 两轮 RC=0 一致 · L5 9/9 · `vibe_metrics --assert` 阻断集 PASSED（治理自指指标入观察集：实测见 `.trae/status_snapshot.json`） |
| **L6** | memory 沉淀 | 写入 | `project_memory.md` + `20261222/topics.md` | ✅ 已写（ratio/D5/Next Actions + 会话 topic） |

**遗留项闭环结论（2026-12-22）**：L1–L6 **全闭环**，其中 L1 为唯一**代码级**闭合（把 §6 不变式从纸面升级为可运行实现 + 回归测试），L2 为唯一**新增治理维度**（`rule_mirror`），L4 为**风险留痕**（未消除，属过程风险）。**未做（有意）**：`DeviceEventSubscriber` stream 消费 traceId 窗口（stream 消费者非 `TaskDecorator` 适用面，另议）；`contract_lock` / `ai_sli_threshold` 两维仍待业务决策（见 §6「❌/⚠️」行）。

---

## 7. 待确认项（需负责人决策后冻结）

1. W1.1 账号域：选 A（迁 auth-service）还是 B（更名对齐现实）？
2. W1.2 影子归属：选 A（迁 shadow-service）还是 B（更名 shadow-audit）？
3. W3.2（D8 缺失模块）：本次做 / 延后 / 不做？
4. W2.4 多租户：是否纳入本周期（横向改造影响全部表）？
5. **【已冻结】成熟度事实源**：`rule-engine` 成熟度三源互斥（architecture-map / README / AGENTS）——**已裁决：SSOT = `services.json.maturity`**（`stable→稳定/已落地`、`evolving→演进中/骨架阶段`，词表见 `gates.json.drift.maturity_tokens`）。W8 后 architecture-map §1 与 README 状态列均由 `gen_topology.py` 从该 SSOT **重写生成**（禁手改），三源互斥问题结构性消除。

---

## 8. 变更记录

> 历史版本行中的数值为**时间点快照**（含已修正的口径误记），仅作变更留痕，**非当前口径**；当前实测值以 `.trae/status_snapshot.json` 为准，禁以本表数值复述现状。

| 日期 | 版本 | 变更 | 触发 |
|---|---|---|---|
| 2026-12-22 | v1 | 初稿：W0–W4 六批 WBS + 依赖 DAG + 耦合矩阵 | 结构完整性评审 D1–D8 |
| 2026-12-22 | v2 | 修正 SQL 计数（34→17）、修复指向未创建文件的坏链 | 文档验收 |
| 2026-12-22 | v3 | 新增 W2.0 事件契约冻结、补 W2.4→W4.1 边、DAG 渲染+拓扑验证并入 W0.2/MERMAID_GATE | Mermaid DAG 验证 |
| 2026-12-22 | v4 | **根因拆解下钻至机制级**（§0.3：R0 总根因 + M1–M4 机制根因，带三源互斥活体实证）；新增 §5.4 **体系自我提升机制**（门禁先行/度量载体/门禁迭代触发器/落地度北极星）；新增 W0.6 GATE_FIRST、W2.5 AI SLI；§6 加**落地状态列**（实测 1/11）；新增待确认项 5（成熟度事实源） | AI-native 完整性评审 G1–G7 |
| 2026-12-22 | v5 | **根因拆解任务化落地**（W6/W7/W5/W9）：交付 `check_gate_first.sh` + `GATE_FIRST.md`（W0.6）、`check_adr_gate.sh` + `docs/adr/0000-template.md`（W0.3）、CI 两 job（`governance-gate-first`/`doc-code-drift-guard`）、`.cursorrules §11`；新增**防回溯追责**机制（`gate_first.grandfathered[]` 路径级存量豁免 + `spec_review.enforce_from` 引用级生效下界），修复边界类门禁（spec-review/ADR）对存量历史的误报；`governance_landing_ratio` 0.5→**0.6**（+`gate_first_coverage`/`adr_coverage` 两维）；§6 落地状态 1/11→**3/12**；全量门禁 **9/9 绿** | WBS 任务化落地 + 全量门禁验证 |
| 2026-12-22 | v6 | **机械化两条纯治理维度**（治 §6「待建」）：① `service_responsibility`——`services.json` 新增 `responsibility` 字段（晋升拓扑 SSOT，与端口/成熟度同源），`check_code_doc_drift.sh` 新增 **D4** 比对 architecture-map §1 职责列；② `risk_register`——新建 `check_risk_register.sh`（状态列受控词表 `status_lexicon` + `struct_debt` 重算↔快照一致），CI job `doc-code-drift-guard` 双步接线；`gates.json` 新增 `risk_register` 段 + 两维 `mechanized:true`；`architecture-map` L20 职责列改标为 `services.json` 投影；AGENTS.md §9/INDEX.md 同步。`governance_landing_ratio` 7/11→**9/11=0.8182**；§6 落地状态 3/12→**5/14**；全量治理门禁 **11/11 绿**（含前端门禁）；两门禁均过**负向测试**（人工注入漂移 → RC=1，还原 → RC=0） | WBS §6 两条待建治理维度机械化 |
| 2026-12-22 | v7 | **元认知+元逻辑复盘 → 4 条修正全量落地（F1–F4）**：① **F1 有效性哨兵**——`negative_test{cmd,expect_rc,runnable}` 入库，`gen_status_snapshot.sh` 分子改「mechanized 且 negative_test 有效」，新建 **元门禁** `check_gate_selftest.sh`（实跑否证：注入故障→断言门禁 RC=expect_rc→还原，5/5 通过，堵「空壳门禁刷分」递归自指）；② **F2 语义双层门禁**——D4 升级为「文本一致 + 已登记 `[gap:<id>]` 偏差」，`gates.json.drift.responsibility_known_gaps` 登记 `auth-account-ownership`，未登记标注即判漂移；③ **F3 生成器优先+权重**——每维加 `anchor∈{code,human}`，新增 `governance_depth_ratio`（code=1.0/human=0.5 加权）；④ **F4 命名诚实+分母防稀释**——`risk_register.semantics` 显式标注「NOT code-truth」，`declared_ids`/`adr_count` 入快照，`vibe_metrics.sh --assert` 新增「depth 不降」「declared↑须 adr↑」两断言。新增 `.trae/checklists/META_AUDIT.md`（元审计三纪律：否证优先/名实一致/锚点诚实，含 GATE-FIRST 声明块）。AGENTS.md §9/INDEX.md 同步；CI `doc-code-drift-guard` 三步接线。**修正口径误记**：`governance_landing_ratio` 0.8182（9/11）→ **0.8571（12/14，含并发并入 3 维）**，`governance_depth_ratio`=0.9；§6 落地状态 5/14→**7/16**（+RULE_MIRROR/META_GATE）；全量治理门禁 **10/10 绿**（9 治理 + 前端）+ 元门禁否证 5/5 | 用户指令「使用元认知和元逻辑复盘……梳理与元思考整理」 |
| 2026-12-22 | v8 | **遗留项 L1–L6 闭环台账入册**（新增 §6.1）：① **L1 代码级闭合**——新建 `MdcTaskDecorator` 并接入 `CrossServiceHttpExecutor.executeBlocking`（裸 `supplyAsync`→`mdcAwareExecutor`）与 `AiLlmExecutorConfig`（`setTaskDecorator`），补 3+1 单测，把 `.cursorrules` §6「traceId 跨线程不丢」从**纸面声明**升级为可运行实现 + 回归；② **L2**=D5 `rule_mirror`（见 v6/v7 已合并）；③ **L3** Wiki 推送 `a7fd3cf..0a8c897`；④ **L4** 并发写风险入 `known-risks` 观测项 G1；⑤ **L5** 全量门禁**两轮一致** RC=0（`check_vibe_gates`/`check_code_doc_drift`/`check_risk_register`/`check_gate_first`/`check_gate_selftest`）+ `vibe_metrics --assert` PASSED；⑥ **L6** memory 沉淀。**口径纪律**：实测结论须「门禁连跑两轮一致 + 代码在位核验」方采信（治并发写导致的抖动误判） | 用户指令「把上面的内容进行梳理和遗留项进行梳理完善」+「优化并完成任务梳理和落地情况梳理」 |
| 2026-12-22 | v9 | **W8 真理层收敛（F5）落地**——治 `META_AUDIT.md §6` 待办「真理层悬空」：把 `architecture-map §1`（四列表：服务/端口/职责/成熟度）与 `README『项目状态』` 从「手写副本（human 锚点，只能比对）」升为「**AIOT-GEN 生成区**（code 锚点，脚本重写）」。① `gen_topology.py` 新增 `_rewrite_region` + `_render_service_table` + `_render_readme_status`（`fix_service_table`/`fix_readme_status`），从 `services.json` 派生、`[gap:<id>]` 偏差标注由 `gates.json.drift.responsibility_known_gaps` 渲染，两文件加入 targets；② `gates.json` 三维 `anchor` **human→code**（`service_table`/`maturity_status`/`service_responsibility`），drift `_comment` 记录生成区；③ 负向验证：手改任一生成区 → `gen_topology.py --check` RC=1 且 D2/D3 报 `DRIFT DETECTED（3 维）`，还原后 NO DRIFT。**实测**：`governance_depth_ratio` 0.9→**0.913**、`landing_ratio` **0.8571**（不变）、`struct_debt`=8；全量治理门禁 **9/9 PASS** + 元门禁 5/5；§6 落地状态 7/16→**8/17**（+SERVICE_TABLE）；§7 待确认项 5（成熟度事实源）**冻结**。`aiot-admin-web`/`edge/aiot-edge-agent` 不属托管面，移入「非托管面」子表 | 用户指令「往下执行，把规划和嘴炮的内容进行落地，进行深度的落地，不要停留在分析和规划上」 |
| 2026-12-22 | v10 | **W9 全量收敛（系统性解决「治理层失序」）**——治 R1–R5 五根因，落地**三层解耦**：① **R3 移除自指定级**——删 `check_vibe_l5.sh` P11 `LANDING_RATIO` 谓词及 `--require-landing-ratio` 标志（原用 `governance_landing_ratio` 决定定级 = Goodhart 自指）；`vibe_metrics.sh --assert` 阻断集收敛为**交付健康口径** `{gate_pass_rate, p0_pending}`，治理自指指标（`struct_debt`/`governance_landing_ratio`/`governance_depth_ratio`/`declared_without_adr`）降级为 **observed 观察集**（报告不阻断）。② **R1/R5 CI 解耦**——`trae-memory-baseline`/`vibe-l5-loop`/`governance-gate-first` 三个治理自省 job 加 `continue-on-error: true`；`deploy.needs` 去掉 `trae-memory-baseline`（治理不再卡产品交付）；产品事实门禁（`service-registry-guard`/`doc-code-drift-guard`）保持阻断。③ **R4 死重退役**——删零调用点 `eval_vibe_rules.sh` + `vibe_rules_baseline.json`，清 5 处引用。④ **R2 单一源**——本文档 §6/§6.1 复述数值改为指向 `.trae/status_snapshot.json`（禁手写复述）。⑤ **冻结新增治理资产纪律**写入 `META_AUDIT.md`。回归：`check_vibe_l5.sh` 9/9、`vibe_metrics --assert` PASSED、`check_vibe_gates`/`gen_topology --check` 全绿 | 用户指令「上面的内容乱七八糟，需要系统性解决」→ AskUserQuestion「全量收敛」 |

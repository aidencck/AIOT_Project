---
owner: market-team
scope: AIOT Cloud · 市场/商业漏斗度量卡（获客→激活→留存→变现→推荐）
updated_at: 2026-12-23
as_of: 2026-12-23
fact_source: docs/product/AIOT_PRODUCT_STRENGTH_ASSESSMENT.md + .agents/product-marketing.md + docs/product/PRODUCT_STRATEGY_PRD.md + .trae/status_snapshot.json + .trae/governance/capability-register.json
status: open-loop（商业闭环完全开环，见 verdict）
---

# 市场/商业漏斗度量卡（AIOT Cloud）

> **口径硬约束**：本卡所有**实测数值**一律指向 SSOT 路径，**禁手写复述**（唯一实测源 = `.trae/status_snapshot.json`；市场侧 = `.agents/product-marketing.md`）。
> 阈值（setpoint）为设定值，允许内联；无法核实一律标 `[待核实]` 并给核实路径；**禁编造市场数字**。
> **不追求精确归因**：AI 引用等新触点影响通常**间接、延迟、累积**，只求方向性口径与可度量闭环。

---

## 0. 项目锚定卡（产出前置 · 反漂移）

| 锚定项 | 内容 | 证据锚点 |
|---|---|---|
| 业务/漏斗范围 | 多租户 AIoT 平台底座（B 端主轴）+ 智能家庭网关样板（C 端） | `.agents/product-marketing.md#战略主轴收口` |
| 当前交付形态 | PoC ✅ / 单客户私有化 ⚠️ / 多客户 SaaS ❌ | `docs/product/AIOT_PRODUCT_STRENGTH_ASSESSMENT.md#0.2` |
| 商业闭环判定 | 完全开环（无租户级计量 / 无计费 / 无套餐 / 无订阅事实源） | `docs/product/AIOT_PRODUCT_STRENGTH_ASSESSMENT.md#3.2`（商业闭环 ❌） |
| 在册北极星 | `capability_closure_rate`（可机检） | `.trae/status_snapshot.json#capability_closure` |
| 目标态商业北极星 | `deployable_tenant_count`（当前无计量 SSOT） | `docs/product/PRODUCT_STRATEGY_PRD.md#4.1` |
| 能力 SSOT | 10 条能力条目（含 metering 缺口） | `.trae/governance/capability-register.json` |
| 计量计费能力 | **注册表中无对应条目** | `.agents/product-marketing.md#商业模式与定价假设`（P0 前置缺口） |

**漂移自检**：指标命名取自实测/在册口径；数据源不产出者标 `[待建]/[待回填]`；归因口径声明边界，未声称「已精确归因」。

---

## 1. North Star（steering 掌舵指标）

- **north_star（在册 · 可机检）**: `capability_closure_rate` = **1.0**（阈值；实测值唯一来源 = `.trae/status_snapshot.json#capability_closure.rate`）
  - 谓词定义: `closed ⟺ 全部 tasks 已勾选 ∧ evidence 全部可达 ∧ capability-matrix 状态=current`
  - 计算公式: `closed 且 must_have 的能力数 ÷ must_have 能力总数`
  - 数据源: `.trae/status_snapshot.json#capability_closure`（生成器 `scripts/gen_status_snapshot.sh`）
  - 门禁: `scripts/check_capability_closure.sh`
  - as_of: 2026-12-23　|　owner: 产品负责人
- **north_star（目标态 · 商业闭环 · 当前开环）**: `deployable_tenant_count` = [待核实]（阈值未定；数据源 = **[待建：项目无计量计费 SSOT]**）
  - 谓词定义: 通过 G4/G6 发布门禁且具备独立 `tenant` 的客户数
  - 计算公式: `count(distinct tenant_id where gate G4=passed ∧ gate G6=passed)`
  - 数据源: **[待建]**（依赖 GAP-01/02/03；未落地前本指标不可度量）
  - as_of: [待回填]　|　owner: 产品负责人 + 市场负责人

> **开环判据**：目标态北极星无 SSOT → 商业闭环开环。在册北极星仅证明「产品能力闭环」，**不代表商业漏斗任一段可度量**。

---

## 2. Funnel（获客 → 激活 → 留存 → 变现 → 推荐）

| 环节 | 指标 | 定义/公式 | 数据源 | 当前状态 | 目标阈值 | 归因口径 |
|---|---|---|---|---|---|---|
| 获客 | `qualified_lead_count`（合格线索数） | 匹配 ICP（Tier-1 中小集成商 / Tier-2 物业科技）的 inbound+outbound 线索计数 | [待建] 无 CRM/线索事实源 | ❌ 无 SSOT | [待核实] | first-touch（渠道来源） |
| 获客 | `channel_lead_share`（渠道线索占比） | 各 GTM 渠道（B 端直销/集成商渠道/开源社区/C 端内容）线索数 ÷ 线索总数 | [待建]（渠道字段缺失） | ❌ 无 SSOT | [待核实] | first-touch |
| 激活 | `tenant_activation_rate`（租户激活率） | 完成「首台设备接入 ∧ 首条命令闭环(desired→ack→影子收敛)」的租户数 ÷ 已部署租户数 | [待建] 缺租户级激活事件表（现有 `device-lifecycle`+`command-control-loop` 已 closed，但无激活埋点） | ❌ 无 SSOT（仅有设备级代理：`.trae/knowledge/known-risks.md` R5 提示未激活偏差） | [待核实] | first-touch + 事件时间线 |
| 留存 | `tenant_retention_rate`（租户留存/续约率） | 到期续约租户数 ÷ 到期租户数（月度口径） | [待建] 无订阅/续约事实源 | ❌ 无 SSOT | [待核实] | multi-touch |
| 变现 | `billable_tenant_count`（可计费租户数） | 产生计费用量的租户数 | [待建] 无计量计费 SSOT（= GAP-01/02/03） | ❌ 无 SSOT（**变现链路缺失**） | [待核实] | multi-touch |
| 变现 | `mrr`（月度经常性收入） | Σ(订阅套餐单价 × 活跃租户数)；单价 [待核实] | [待建] 无账单事实源 | ❌ 无 SSOT | [待核实] | multi-touch |
| 推荐 | `referral_customer_count`（推荐成交客户数） | 由既有客户/Design Partner 推荐成交的客户数 | [待建] 无推荐/NPS 事实源 | ❌ 无 SSOT | [待核实] | multi-touch |

> **覆盖结论**：**有 SSOT 段数 = 0 / 5**（五段全部无租户级可度量事实源；变现段为全链最硬阻断）。

---

## 3. Attribution（归因口径）

- **归因方式（按段）**：
  - 获客：**first-touch**（首次渠道触点）——当前无 UTM/lead source 字段。
  - 激活：**first-touch + 事件时间线**（首个设备接入到首条命令闭环的事件序）。
  - 留存 / 变现 / 推荐：**multi-touch**（多触点，含续约前运营触达）。
- **边界说明**：AI 引用 / 内容 / 开源社区等触点影响通常**间接、延迟、累积**；本卡只求**方向性口径**，**不追求精确归因**，禁止声称「已精确归因 ROI」。
- **当前缺失埋点（阻断归因）**：
  - 渠道 UTM / lead source（获客 first-touch 无锚）
  - 租户激活事件流（激活时序无锚）
  - 用量计量事件（变现 multi-touch 无锚）
  - 续约/流失事件（留存无锚）
  - 推荐/NPS 记录（推荐无锚）

---

## 4. Gap 清单（Machine-Readable Gap）

> 每条 = 打通商业闭环必须新建的**计量事实源/埋点**。`capability_id` 对应 `.trae/governance/capability-register.json`；无对应者标 `[待新增]`。

| 缺口 id | 所需能力 | capability_id | 阻断漏斗段 |
|---|---|---|---|
| GAP-01 | 租户级用量计量事实源（usage metering） | `commercial-metering`（已落地，门禁 `check_metering.sh`） | 变现 |
| GAP-02 | 订阅/套餐事实源（subscription / plan） | `commercial-metering`（已落地，门禁 `check_metering.sh`） | 变现 |
| GAP-03 | 计费/账单导出（billing export） | `commercial-metering`（已落地，门禁 `check_metering.sh`） | 变现 |
| GAP-04 | 租户激活事件埋点（activation events） | `device-lifecycle` + `command-control-loop`（已 closed，缺事件埋点） | 激活 |
| GAP-05 | 获客线索来源表 / UTM（lead source attribution） | `[待新增] lead-attribution` | 获客 |
| GAP-06 | 租户留存/续约事实源（tenant retention） | `[待新增] tenant-retention` | 留存 |
| GAP-07 | 推荐 / NPS 事实源（referral / NPS） | `[待新增] referral-nps` | 推荐 |

- **优先序**：GAP-01/02/03（变现硬前置，P0）> GAP-04（激活，P0）> GAP-05/06/07（P1）。
- **落地约束**：GAP-01/02/03 已入 `.trae/governance/capability-register.json`（id=`commercial-metering`，`closed=true`）并挂门禁 `scripts/check_metering.sh`（已建，rc=0），计量事实源已纳入治理闭环。

---

## 5. Guardrails（护栏 · 防以坏方式变好 / 防 Goodhart）

guardrails:
  - 跨租户越权拦截率 = 100%（防「放宽隔离换增长」；源 `TenantIsolationInterceptorTest.java` + `V1_1_13__multi_tenant.sql`，见 `docs/product/PRODUCT_STRATEGY_PRD.md` AC-P0-05）
  - main 分支 CI `conclusion = success`（交付信誉下限；源 `.trae/status_snapshot.json#ci_state`，AC-P0-01）
  - 客户最小 profile 单节点业务内存上限 ≤ 8GB（防交付成本劣化；源 `compose/compose.base.yml`，AC-P0-07）
  - 告警触达 P95 ≤ 60s ∧ 成功率 ≥ 99%（运营质量下限；源 `NotificationDispatchService.java`，AC-P0-06）
  - `struct_debt` 单调下降（防技术债以增长名义累积；源 `.trae/status_snapshot.json#struct_debt`，`vibe_metrics.sh --assert`）

---

## 6. 度量卡 verdict（机读）

**人类可读摘要**：

```
北极星结构: steering_count=1(north_star) / guardrail_count=5
funnel_coverage: 0 / 5（五段均无租户级可度量 SSOT）
open_gaps: 7（变现 3 / 激活 1 / 获客 1 / 留存 1 / 推荐 1）
as_of: 2026-12-23
verdict: 不通过 —— 商业闭环完全开环（funnel_coverage=0/5，目标态北极星无 SSOT）
```

**机读 verdict JSON**：

```json
{
  "skill": "market-team-analytics",
  "north_star": {
    "active": "capability_closure_rate",
    "active_source": ".trae/status_snapshot.json#capability_closure.rate",
    "threshold": 1.0,
    "target_state": "deployable_tenant_count",
    "target_state_source": "[待建：无计量计费 SSOT]"
  },
  "funnel_coverage": "0/5",
  "funnel_stages": {"acquisition": false, "activation": false, "retention": false, "monetization": false, "referral": false},
  "attribution": "first-touch(获客/激活) + multi-touch(留存/变现/推荐)；AI 引用影响=间接/延迟/累积",
  "open_gaps": ["GAP-01", "GAP-02", "GAP-03", "GAP-04", "GAP-05", "GAP-06", "GAP-07"],
  "northstar_structure_ok": true,
  "steering_count": 1,
  "guardrail_count": 5,
  "as_of": "2026-12-23",
  "value": 0.0,
  "threshold": 1.0,
  "pass": false,
  "degraded": true,
  "gate": "scripts/analytics_gate.sh 缺失 → 降级人工结构 checklist",
  "verdict": "不通过",
  "handoff": {"strategy": true},
  "blockers": ["商业闭环完全开环：无租户级计量/计费/套餐/订阅事实源", "目标态北极星 deployable_tenant_count 无 SSOT"]
}
```

---

## 下一步行动

| 序号 | 任务 | 委派 | 验收锚点 |
|---|---|---|---|
| 1 | 立项计量计费事实源（GAP-01/02/03）并注册能力单元 | `architecture-architect` | `commercial-metering` 入册 + `check_metering.sh` rc=0 |
| 2 | 新增租户激活事件埋点（GAP-04） | `backend-architect` | `tenant_activation_rate` 可计算 |
| 3 | 新增 lead source / UTM 字段（GAP-05） | `devops-architect` | first-touch 归因可解析 |
| 4 | 建留存/推荐事实源（GAP-06/07） | `backend-architect` | `tenant_retention_rate` / `referral_customer_count` 可计算 |
| 5 | 回填各段 as_of + 目标阈值（[待核实] → 实测） | `market-team-analytics` | 本卡 `funnel_coverage > 0/5` |

> **漂移留痕**：本卡与 `.trae/status_snapshot.json`、`docs/product/*`、`.agents/product-marketing.md` 冲突时，以各 SSOT 为准。

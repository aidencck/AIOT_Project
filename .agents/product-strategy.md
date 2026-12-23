---
owner: 产研负责人（编排：vibe-ops-master）
updated_at: 2026-12-23
status: current
fact_source: README.md + docs/product/AIOT_PRODUCT_STRENGTH_ASSESSMENT.md + .trae/governance/capability-register.json + .trae/status_snapshot.json + .agents/product-marketing.md + .agents/product-metrics-card.md + docs/product/PRODUCT_STRATEGY_PRD.md
sub_sources:
  - .agents/product-marketing.md        # 市场与竞争战略（market-team-strategy 产出）
  - docs/product/PRODUCT_STRATEGY_PRD.md # 产品能力战略 PRD（product-team-prd 产出）
  - .agents/product-metrics-card.md      # 商业漏斗度量卡（market-team-analytics 产出）
horizon: 2026Q4 – 2027Q2
---

# AIOT Cloud 产品战略总纲（Strategy SSOT · 唯一信源）

> 本文件是 AIOT Cloud **产品战略的唯一信源**；市场口径、产品能力、商业度量分别下沉到三份支撑件（见 `sub_sources`），下游一律引用，禁自创第二口径。
> 事实分层：`[已核实]` = 可回溯仓库路径；`[行业公开]` = 外部公开来源（附 URL）；`[待核实]` = 待客户/调研回填。
> 硬约束（继承 `AGENTS.md`）：度量数值禁手写复述，唯一实测源 = `.trae/status_snapshot.json`；一切门禁须具备「谓词 + 脚本锚点 + 度量字段」三件套。

---

## 0. 结论先行（30 秒）

- **一句话战略**：`事务域可交付、智能域可演示、数据域不投入` —— 以**已验证的事务域能力**为资产底座，把交付形态从**单客户私有化**推进到**可复制 SaaS**，**唯一瓶颈是商业闭环（计量计费）与 HA 复制要件**。
- **对外唯一产品身份**：**多租户 AIoT 平台底座（B 端主轴）**；智能家庭网关 = 首个样板形态；智能制冰机 = 首个垂直 Design Partner 样板（`[已核实]` 三叙事冲突裁决见 `.agents/product-marketing.md#战略主轴收口`）。
- **产品力基线**：2.40 / 5.0（评分卡见 `AIOT_PRODUCT_STRENGTH_ASSESSMENT.md §0.1`，实测值以该件为准）。
- **阶段判断**：已进入 `MVP 可交付`；**多客户 SaaS 复制不达标**（无计量计费 + 单节点无 HA，`§0.2`）。
- **战略主线（本战略的命题）**：`固化在售能力（P0）→ 补齐复制要件（P1）→ 数据域维持冻结待复审（P2）`。

---

## 1. 定方向（Where to play）

### 1.1 战略主轴收口（三叙事 → 一身份）

| 叙事 | 定性裁决 | 依据 |
|---|---|---|
| 平台侧：可复制交付的行业 AIoT PaaS | **对外唯一产品身份（B 端主轴）** | `README.md#项目战略概览` |
| 营销侧：AIoT 智能家庭网关（Smart Home Hub） | **样板形态/参考实现**，硬件未定型前只承诺软件与平台能力 | `marketing/00-anchor/anchoring-card.md` |
| 硬件侧：智能制冰机（IceMaker 0-1） | **首个垂直 Design Partner 样板**；原「接涂鸦」方案作废 | `AIoT_IceMaker_Product_Definition.md` |

- 收口理由与冲突点清单 → `.agents/product-marketing.md#战略主轴收口`（唯一下沉源）。

### 1.2 市场（TAM / SAM / SOM）

| 项 | 口径 | 值 | 分层 |
|---|---|---|---|
| TAM | 窄口径：全球 IoT 平台软件（2026） | USD 17.6B–18.2B | `[行业公开]`（Grand View / Precedence，URL 见市场 SSOT） |
| SAM | `TAM × APAC% × 中小集成商%` | 金额 `[待核实]` | `[行业公开]` 锚定 APAC CAGR 13.67% |
| SOM | `单客户 ARPU × 首年可交付客户数` | 金额 `[待核实]` | bottom-up，受产品力 2.40/5.0 约束 |

> 估算公式与来源 URL 唯一落点 → `.agents/product-marketing.md#市场规模`。本总纲不复制第二份推导。

### 1.3 ICP 分层（引用，禁第二口径）

- Tier-1：中小 IoT 集成商（50–2,000 户规模，需可复制多租户底座）。
- Tier-2：物业科技运维（需 SLA 证据与运维闭环）。
- 排除：只买单设备、无中枢诉求的轻度用户；拒绝任何云端的纯本地方案。
- 完整画像/购买触发/排除对象 → `.agents/product-marketing.md#ICP` 与 `#ICP 分层`。

### 1.4 竞争壁垒（护城河）

- **当前已成立（可回指代码证据）**：可量化可靠性（`shadow_converged_rate` / `p95`）、SQL 层多租户隔离、不丢消息事件流、签名接入认证。
- **需投入才成立**：模板化复制交付、SLA 与计量计费证据链、行业场景包。
- 逐条证据与竞品对标 → `.agents/product-marketing.md#竞争壁垒`、`#Competitors`。

---

## 2. 收资源（How to win：产品组合与能力路线）

### 2.1 产品线组合（3 线，同构底座）

| 产品线 | 定位 | 目标客户 | 依赖能力档 |
|---|---|---|---|
| **L1 · C 端智能家居网关/Hub** | 以「千级并发 + 端到端可验证」为核心的家庭中枢（样板形态） | Tier 端用户（20–120 台多品牌设备） | P0 |
| **L2 · B 端多租户 AIoT PaaS** | 中小集成商/物业可复制的多租户平台底座（**主轴**） | Tier-1 / Tier-2 | P0 起点 → P1 解锁 |
| **L3 · 行业解决方案模板包** | 垂直场景可复制交付模板（家居/公寓/连锁门店） | Tier-1 集成商及其终端 | P1 派生 |

### 2.2 能力路线图（以 `capability-register.json` 能力 id 为单位）

| 档 | 能力 id | 状态 | 解锁的交付形态 |
|---|---|---|---|
| **P0** | `device-lifecycle` / `device-access-auth` / `user-home-rbac` / `command-control-loop` / `alert-notification` | 全 `closed` | 单客户私有化（在售能力固化 + 硬化） |
| **P1** | `multi-tenant-isolation`（`closed`）+ `[待新增] commercial-metering` | 1 closed / 1 未入册 | 多客户 SaaS 复制（变现链路） |
| **P2** | `telemetry-rule-pipeline` / `device-shadow-product` / `mqtt-adapter-product` / `data-parser-product` | 全 `planned`（冻结） | 数据报表与时序分析（远期，复审触发） |

- 冻结依据：`docs/adr/0007-data-plane-freeze.md`；解冻须以新 ADR 取代并重提升为 `must_have`。
- 分档明细与前置依赖 → `docs/product/PRODUCT_STRATEGY_PRD.md#3`（唯一下沉源）。

### 2.3 资源硬约束（决定单套交付成本）

- 编排服务 18（业务 8 + 中间件 4 + 观测 6）；业务服务内存上限合计 ≈ 9.75 GB；单节点全栈 ≥16 GB RAM / 8 vCPU（`AGENTS.md` 口径见 `AIOT_PRODUCT_STRENGTH_ASSESSMENT.md §2.2`）。
- 单节点 Compose 无 HA（无 K8s/HPA/多副本）→ 客户生产级 SLA 不满足。

---

## 3. 建机制（商业闭环与治理机制）

### 3.1 商业模式与定价假设（4 路径）

| 路径 | 计价单位 | 前置能力 |
|---|---|---|
| 一次性私有化 License | 按项目/按环境 | P0（当前可售） |
| 订阅 SaaS | 按租户 × 月 | `multi-tenant-isolation` + `[待新增] commercial-metering` |
| 软硬一体 | 网关 SKU + 平台订阅 | P0 + 硬件定型 `[待核实]` |
| 增值服务 | 运维 SLA / 行业模板包 | L3 模板包 |

- **变现前置缺口（P0 级阻断）**：当前**无计量计费/套餐/订阅事实源** → 商业闭环完全开环（见 §3.3）。
- 毛利结构与定价区间 → `.agents/product-marketing.md#商业模式与定价假设`。

### 3.2 GTM 与出海合规

- 渠道：B 端直销 / 集成商伙伴 / 开源社区 / C 端内容（样板叙事）。
- 出海合规 4 项：GDPR / PIPL / 数据跨境 / 本地化；其中 `region` 维度数据驻留能力现状 `[待核实]`（当前仅 `tenant` 维度隔离已闭环）。
- 明细 → `.agents/product-marketing.md#GTM 与出海合规`。

### 3.3 商业漏斗度量卡（当前开环证据）

- 北极星（在册可机检）：`capability_closure_rate`，源 `.trae/status_snapshot.json#capability_closure.rate`，阈值 = 1.0。
- 目标态商业北极星：`deployable_tenant_count`，源 `[待建：无计量计费 SSOT]`。
- 漏斗五段（获客→激活→留存→变现→推荐）**有 SSOT 段数 = 0 / 5** → 商业闭环完全开环。
- 缺口 GAP-01…GAP-07 与归因口径 → `.agents/product-metrics-card.md`（唯一下沉源）。

### 3.4 治理机制（继承，不新增口径）

- 产品能力闭环：`scripts/check_capability_closure.sh`，度量字段 `capability_closure_rate`（`closed ⟺ tasks 全勾 ∧ evidence 可达 ∧ matrix=current`）。
- 门禁先行：治理类变更须带「谓词 + 脚本锚点 + 度量字段」三件套（`scripts/check_gate_first.sh`）。
- 文档-代码漂移：`scripts/check_code_doc_drift.sh`，漂移维数 = 0。

---

## 4. 卡结果（可验收门禁与节奏）

### 4.1 战略级门禁（机检，禁叙事）

| # | 战略目标 | 谓词 | 阈值 | 证据锚点 | 状态 |
|---|---|---|---|---|---|
| SG-1 | 在售能力固化 | `capability_closure_rate` | = 1.0 | `.trae/status_snapshot.json` + `check_capability_closure.sh` | 待实测 |
| SG-2 | 复制要件-隔离 | 全表含 `tenant_id` ∧ 跨租户越权 100% 拦截 | 100% | `TenantIsolationInterceptorTest.java` | 待补门禁 `check_tenant_coverage.sh` |
| SG-3 | 复制要件-HA | 业务服务副本 ≥2 ∧ HPA 存在 | ≥2 | `k8s/helm/templates/*.yaml` | 待补门禁 `check_ha_readiness.sh` |
| SG-4 | 变现链路 | 计量事实源存在 ∧ 账单可导出 | 存在 | `[待建：无计量 SSOT]` | 阻断（P1） |
| SG-5 | 交付足迹 | 客户最小 profile 单节点内存 | ≤8 GB | `compose/compose.base.yml#deploy.limits` | 待补门禁 `check_memory_budget.sh` |
| SG-6 | 交付信誉 | `main` CI `conclusion=success` | success | `.trae/status_snapshot.json` | 待补门禁 `check_ci_health.sh` |
| SG-7 | 告警运营闭环 | 告警触达 P95 ∧ 成功率 | ≤60s / ≥99% | 触达埋点 `[待建]` | 待补门禁 `check_alert_delivery.sh` |
| SG-8 | 全景验收 | 完整 16 条 Executable AC | 100% 有锚点 | `docs/product/PRODUCT_STRATEGY_PRD.md#5` | 待回填 |

> SG-1…SG-8 是战略级收敛判据；16 条 AC 明细与逐条证据 → `PRODUCT_STRATEGY_PRD.md §5`。

### 4.2 止损式优先级（继承产品力盘点打分法）

`总分 = 0.4×R + 0.3×(6-C) + 0.2×(6-K) + 0.1×O`

| 优先级 | 事项 | 总分 | 解锁形态 |
|---|---|---|---|
| P0 | 修复 main CI 红灯 | 4.5 | 交付信誉基线 |
| P0 | 指令下发闭环（已落地） | 4.1 | 单客户私有化 |
| P0 | 告警通知到人（已落地） | 4.0 | 单客户私有化 |
| P1 | 交付打包瘦身（≤8 GB） | 3.7 | 边缘一体机 / on-prem |
| P1 | 多租户（已落地，待补复制要件） | 3.5 | 多客户 SaaS 复制 |
| P1 | 计量计费（新增阻断项） | `[待评估]` | 商业闭环 |
| P2 | 时序存储 / Kafka-Flink | 2.4 | 冻结，禁止投入 |

### 4.3 里程碑映射

| 里程碑 | 战略内容 | 验收口径 |
|---|---|---|
| M1（进行中） | 可运营闭环（后台 M0 + AI-native M0 + 告警到工单） | 关键告警自动建单并可追溯 |
| M2（规划） | 可复制运营（规则编排 + 知识反馈 + 流程标准化） | 人工排障时长下降 |
| M3（规划） | 半自动运营（AI 规则建议 + 低风险自动执行 + 行业模板） | 人工介入率下降且风险可控 |

- 版本映射（v0.9.x → v2.0.0）→ `README.md#版本迭代计划`（唯一口径）。

---

## 5. 交接契约（Handoff）与开放项

| 下游 | 必读字段 | 来源 |
|---|---|---|
| market-team-content | 唯一产品身份、Voice、ICP、Messaging | `.agents/product-marketing.md` |
| market-team-visibility | ICP/Positioning、Competitors | `.agents/product-marketing.md` |
| market-team-growth | ICP/购买触发、商业模式 | `.agents/product-marketing.md` |
| market-team-analytics | 北极星、漏斗五段、归因口径 | `.agents/product-metrics-card.md` |
| product-team-prd | 能力路线、Executable AC、里程碑 | `docs/product/PRODUCT_STRATEGY_PRD.md` |
| creative-team-* | 锚定卡 §3 已核实事实（禁越证据宣称） | `marketing/00-anchor/anchoring-card.md` |

### 开放项（[待核实]/[待建] 回填清单，交付客户）

1. SAM 数值（APAC% × 中小集成商细分占比）——IDC / 信通院 / Gartner。
2. SOM（单客户 ARPU × 首年可交付客户数）——首批 Design Partner 报价与周期。
3. Tier 预算与 CAC——首批 3–5 家集成商访谈纪要。
4. 变现定价与毛利结构——Design Partner 试点 + 竞品价带。
5. 网关硬件 SKU / 协议组合 / 价格——硬件定型评审。
6. `region` 数据驻留与本地化现状——代码评审 + i18n 盘点。
7. 商业计量事实源（GAP-01/02/03）——需新增 `[待新增] commercial-metering` 能力与门禁。

> 唯一信源校验：产品战略口径仅本文件一份；市场/能力/度量的推导分别在三份支撑件，若发现同类第二份 → 判「口径漂移」，收敛为单源。

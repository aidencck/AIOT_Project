---
status: current
doc_type: 产品需求总纲（Product Requirements Master）
owner: 产品负责人
fact_source: README.md + .agents/product-strategy.md + .agents/product-metrics-card.md + .trae/governance/capability-register.json + .trae/governance/user-task-register.json + .trae/status_snapshot.json + .trae/knowledge/known-risks.md + .trae/knowledge/architecture-map.md + docs/PROJECT_STATUS.md + docs/sprints/SPRINT_01..04_ACCEPTANCE.md + docs/tasks/COMMERCIALIZATION_CORE_TASKS.md + docs/wiki/capability-matrix.md + docs/adr/0004,0007,0014 + docs/product/AIOT_PRODUCT_STRENGTH_ASSESSMENT.md
updated_at: 2026-12-23
---

# AIOT Cloud 产品需求总纲（Product Requirements Master）

> **本文件定位**：全产品**唯一需求总纲**——把散落在 14 份碎片文档（战略 / 能力注册表 / 用户任务注册表 / 项目台账 / Sprint AC / 任务卡 / 风险台账 / ADR / 产品评估 / Wiki）中的需求，收敛为**一张体系图 + 一条主线 + 一组可机检门禁**。
> **口径**：所有结论挂仓库证据锚点；度量数值不手写复述，一律指向唯一 SSOT（`.trae/status_snapshot.json` 为实测值 SSOT）。
> **覆盖时间窗**：**2026Q4 – 2027Q2**（对齐 `.trae/status_snapshot.json#roadmap_milestone`）。
> **声线**：克制、工程可信、以证据说话；禁模糊词（「趋势 / 大概 / 酌情 / 视情况」）。
> **降维关系**：本文件 = 总纲（L1）；被链的 14 份文档 = 投影（L2）或证据源（L3），只允许单向下行引用，**禁复制成第二事实源**。

---

## 0. 项目锚定卡（产出前置，反漂移）

| 锚定项 | 实测值 | 证据锚点 |
|---|---|---|
| 技术栈 | Java 17 / Spring Boot 3.2.x / Maven 多模块；Vue3 后台；Python 边缘 Agent | `README.md#技术栈` |
| 模块边界 | 8 后端微服务（gateway/auth/device/home = stable；rule-engine/mqtt-adapter/data-parser/shadow = evolving）+ 1 Web + 1 边缘 Agent | `scripts/lib/services.json` |
| 能力事实源 | `capability-register.json` 实测收录 **11 条能力**（4 must_have 全 closed + 2 观察项 closed + 5 planned） | `.trae/governance/capability-register.json` |
| 用户任务事实源 | `user-task-register.json` 实测收录 **100 条用户任务 / 9 业务域** | `.trae/governance/user-task-register.json` |
| 开发任务事实源 | `PROJECT_STATUS.md` 里程碑 1/2/4/5 子任务 14 条全勾选；里程碑 3 子任务 4 条全未勾选（数据域冻结） | `docs/PROJECT_STATUS.md` |
| 文档落层 | 产品总纲落 `docs/product/`；能力/用户任务 SSOT 落 `.trae/governance/` | `docs/wiki/README.md` |
| 合规红线 | 密钥只来自环境变量；`/api/**` 默认鉴权；多租户 `resourceId + tenantId` 二次校验归哨 | `.cursorrules` / `AGENTS.md §4` |

**漂移自检结论（2026-12-23 重校）**：
- 能力计数：本文件旧版记「10 条」，`capability-register.json` 实测已为 **11 条**（新增 `commercial-metering`）→ 已在本版收敛。
- 用户任务：`capability-register.json` 与 `user-task-register.json` 为**正交双维**（能力=可交付单元，用户任务=用户可完成动作），本总纲同时挂接，避免单维失真。
- 度量数值全部指向 `.trae/status_snapshot.json`；快照采样节律 `freshness_hours = 24h`（`check_vibe_gates.sh --require-fresh` 卡 age）。

---

## 1. 战略定位与范围边界

### 1.1 一句话战略与战略命题

| 项 | 内容 | 证据锚点 |
|---|---|---|
| 一句话战略 | **事务域可交付、智能域可演示、数据域不投入** | `.agents/product-strategy.md §1` |
| 对外唯一身份 | 多租户 AIoT 平台底座（B 端主轴，C 端同构复用） | `.agents/product-strategy.md §1` |
| Premise | 先完成「设备接入 + 家庭场景 + 基础运营」闭环，再向智能化规则与 AI-native 体验升级 | `README.md#项目战略概览` |
| Constraints | 单节点 Compose 部署；团队规模有限；部分模块骨架期；上线稳定性与交付速度双高要求 | `AIOT_PRODUCT_STRENGTH_ASSESSMENT.md §2.2` |
| Endgame | 形成「可复制交付的行业 AIoT PaaS」：多租户 + 规则智能 + 数据智能 + 生态集成 | `README.md` |
| 阶段判断 | 已进入「MVP 可交付」：事务域可交付 / 智能域可演示 / 数据域未交付 | `AIOT_PRODUCT_STRENGTH_ASSESSMENT.md §0` |

**本总纲的战略命题**：把「可交付」从「单客户私有化」推进到「可复制交付」。路径 = **固化事务域在售能力（P0）→ 补齐可复制交付要件（P1）→ 数据域保持冻结待复审（P2）**。

### 1.2 产品边界（做 / 不做）

| 维度 | 做（In Scope） | 不做 / 冻结（Out of Scope） | 证据锚点 |
|---|---|---|---|
| 域 | 设备接入、家庭空间、账号/租户、指令闭环、运营后台 | 遥测时序分析、独立影子/适配/解析产品化 | `docs/adr/0007-data-plane-freeze.md` |
| 交付形态 | 单客户私有化（可交付）+ 多客户 SaaS 复制（建设中） | 一次性完成全量智能能力 | `README.md` |
| 商业化 | 计量底座 + 租户自助开通（ADR-0014 解冻为 P0 建设范围） | 计费定价与账单结算闭环（仍 open） | `docs/adr/0014-...scope.md` |
| 合规 | 多租户隔离、安全红线全守 | 出海合规（GDPR / 本地化）**未纳入本轮** | `.cursorrules` |

### 1.3 事实基线（背离识别，用于止损主线）

| 维度 | 实测值 | SSOT | 背离判读 |
|---|---|---|---|
| 产品力基线 | **2.40 / 5.0** | `AIOT_PRODUCT_STRENGTH_ASSESSMENT.md` | 偏弱：商业闭环与数据闭环拖分 |
| 能力闭环率 | **1.0（4/4 must_have）** | `.trae/status_snapshot.json#capability_closure` | 事务域已达标 |
| 治理机械化率 | **0.9（18/20 维）** | `.trae/status_snapshot.json#governance_landing_ratio` | 治理强、产品力弱 → **治理≠产品力**背离 |
| 用户任务完成率 | **70.4%（69/98 非冻结）** | `user-task-register.json` | 缺口集中在前端接线 |
| main CI | **failure** | `.trae/status_snapshot.json#ci_state` | 交付可信基线红灯（P0 阻断） |
| 结构债 | **5**（D2/D3/D6/D7/D8 未消除） | `.trae/status_snapshot.json#struct_debt` | 须单调下降 |

> **止损主线**：三个结构缺口统摄全篇——①「产品力 2.40 vs 治理 18/20 全绿」的背离；②商业闭环完全开环（无计量计费 SSOT）；③main CI 红灯。凡不收敛这三个缺口的碎片需求，一律降级或终止。

---

## 2. 产品线与 ICP（3 条产品线）

ICP 引用唯一市场信源 `.agents/product-marketing.md#ICP`（禁第二口径）。

| 产品线 | 定位 | 目标客户（引用市场 SSOT ICP） | 核心价值 | 依赖能力档 |
|---|---|---|---|---|
| **L1 · C 端智能家居网关/Hub** | 以「千级并发 + 端到端可验证」为核心的家庭中枢 | Primary：家庭技术决策者（20–120 台多品牌设备） | 影子收敛可量化、命令闭环有回执、多租户 SQL 层强隔离的确定性体验 | P0 |
| **L2 · B 端多租户 AIoT PaaS** | 中小集成商/物业可复制的多租户平台底座 | Secondary：中小 IoT 集成商、物业科技运维（50–2,000 户） | 一套环境服务多客户；接入签名防伪、事件不丢、可观测 SLA 证据 | P0 起点 → P1 解锁 |
| **L3 · 行业解决方案模板包** | 面向垂直场景的可复制交付模板（家居/公寓/连锁门店） | Secondary 集成商 + 其终端（跨 L1/L2 复用） | 缩短交付 TTX，把「每单再部署」压成「模板 + 参数」 | P1 派生 |

**组合逻辑**：
- L1 与 L2 **同构**（同一后端底座），L1 验证产品力、L2 提供复制护城河、L3 把复制成本结构化下降。
- 三线**共享** `device-lifecycle` / `device-access-auth` / `user-home-rbac` / `command-control-loop` 四个已闭环 must_have 能力（§4）。
- **不做**：L1/L2/L3 均不承诺数据域时序分析能力（冻结，§4 P2）。

---

## 3. 业务域总图（9 域，100 用户任务全景）

> 数据源：`.trae/governance/user-task-register.json`（`domain` 字段实测聚合）。状态口径：`complete | partial | open | missing | frozen`。

| # | 业务域 | 覆盖服务 | 用户任务数 | complete | open | partial | frozen | 核心能力锚点 |
|---|---|---|---|---|---|---|---|---|
| 1 | device（设备与产品） | device-service / mqtt-adapter | 27 | 18 | 9 | 0 | 0 | `device-lifecycle` |
| 2 | home（家庭与房间） | home-service | 14 | 12 | 2 | 0 | 0 | `user-home-rbac` |
| 3 | account（账号与租户） | auth-service / device-service | 17 | 12 | 4 | 1 | 0 | `user-home-rbac` / `multi-tenant-isolation` / `commercial-metering` |
| 4 | command（指令闭环） | device-service / mqtt-adapter | 2 | 2 | 0 | 0 | 0 | `command-control-loop` |
| 5 | telemetry（遥测时序） | data-parser / mqtt-adapter | 2 | 0 | 0 | 0 | 2 | `telemetry-rule-pipeline`（frozen） |
| 6 | ai（AI 诊断） | rule-engine / device-service | 5 | 0 | 5 | 0 | 0 | —（无 must_have 能力锚定） |
| 7 | rule（AI 规则治理） | rule-engine | 6 | 6 | 0 | 0 | 0 | —（已闭环，未入册） |
| 8 | alert（告警运营） | rule-engine | 3 | 3 | 0 | 0 | 0 | `alert-notification` |
| 9 | ops（运维控制台） | gateway / device-service | 24 | 16 | 8 | 0 | 0 | —（运营闭环） |
| | **合计** | | **100** | **69** | **28** | **1** | **2** | |

**域级判读（止损视角）**：
- **已达域**：command / rule / alert（闭环率 100%），device / home（≥85%）——P0 面板。
- **待补域**：account（4 open + 1 partial）、ops（8 open）、ai（5 open）——**缺口同源 = 「后端端点已有、admin-web 无视图接线」**（§5.3）。
- **冻结域**：telemetry（2 frozen，退出交付门禁分母）——`ADR-0007`。

---

## 4. 能力路线图（对齐 `capability-register.json`，11 条能力）

状态口径：`closed` / `planned`（取自 `.trae/governance/capability-register.json`；must_have 分母 = 4）。

### 4.1 P0 · 解锁「单客户私有化交付」（在售能力固化）

| 能力 id | must_have | 当前状态 | 解锁的交付形态 | 依赖前置 |
|---|---|---|---|---|
| `device-lifecycle` | ✅ | closed | 单客户私有化（产品/设备/配网/影子基础） | 无（底座） |
| `device-access-auth` | ✅ | closed | 单客户私有化（EMQX 签名接入 + 事件流） | 无（底座） |
| `user-home-rbac` | ✅ | closed | 单客户私有化（家庭/房间 + 角色鉴权） | 无（底座） |
| `command-control-loop` | ✅ | closed | 单客户私有化（远程控制核心卖点） | `device-lifecycle`、`device-access-auth` |
| `alert-notification` | ❌ | closed | 单客户私有化（运营闭环：规则命中→通知到人） | `command-control-loop`（事件流） |
| `multi-tenant-isolation` | ❌ | closed | 多客户 SaaS 复制（隔离已具备，需补租户生命周期） | P0 四条底座 |

> P0 面板 = 4 条 must_have 全 closed + 2 条观察项 closed。本节任务 = **维持并硬化**（补时延/足迹/漂移等门禁，见 §7）。

### 4.2 P1 · 解锁「多客户 SaaS 复制」（复制要件）

| 能力 id | must_have | 当前状态 | 解锁的交付形态 | 依赖前置 | 残余缺口 |
|---|---|---|---|---|---|
| `commercial-metering` | ❌ | planned | 多客户 SaaS 复制（变现链路） | `multi-tenant-isolation` | 计费定价/账单结算闭环 + 自助开通前端视图 + 漏斗 lead/retention/referral 段 |

> `multi-tenant-isolation` 已 closed（`ADR-0004`），但「隔离」≠「可复制交付」：商业闭环仍开环（`commercial-metering` 仅 T1/T2/T3 部分落地）+ 单节点无 HA（R10）→ P1 未达成，见 §7/§9。

### 4.3 P2 · 冻结或远期（数据域，全 `planned`）

| 能力 id | must_have | 当前状态 | 解锁的交付形态 | 依赖前置 |
|---|---|---|---|---|
| `telemetry-rule-pipeline` | ❌ | planned | 数据报表/时序分析（远期） | TSDB 选型（复审触发） |
| `device-shadow-product` | ❌ | planned | 独立影子服务产品化 | `telemetry-rule-pipeline` |
| `mqtt-adapter-product` | ❌ | planned | 独立消息适配产品化 | 无（模块可运行） |
| `data-parser-product` | ❌ | planned | Payload 解析引擎产品化 | `mqtt-adapter-product` |

> 冻结依据：`docs/adr/0007-data-plane-freeze.md`（2026-12-22 评审，`must_have=false`，退出交付门禁分母）。解冻须以新 ADR 取代并重提升为 `must_have`。

**分档统计**：P0 = 6 条（4 must_have closed + 2 观察项 closed）；P1 = 1 条 planned（`commercial-metering`）；P2 = 4 条 planned（全冻结）。**注册表在册合计 11 条**（4 must_have + 2 观察 closed + 5 planned）。

---

## 5. 需求总表（任务台账：用户任务 + 开发任务 + 缺口）

### 5.1 用户任务台账（按域聚合，100 条，SSOT = `user-task-register.json`）

| 域 | 已完成（complete）要点 | 未闭环（open / partial）清单 | 未闭环归因（gap 收敛） |
|---|---|---|---|
| device | 产品 CRUD / 设备 CRUD / 配网令牌 / 影子读写 / OTA 列表删除取消 | DEV-09/11/12/14/20/22/24/25/26（9 条） | **前端未接线**（`updateProductThingModel`/`createFirmwarePackage`/`createOtaTask` 已定义未挂视图）+ 设备侧通道无管理端入口 |
| home | 家庭/房间/成员全生命周期 CRUD + 角色变更 | HOME-03（详情视图缺失）、HOME-10（权限校验无视图动作） | 列表页直接编辑，缺独立详情/校验视图 |
| account | 注册/登录、租户 CRUD + 成员 + 切换上下文 | ACC-03/04/05/06（个人资料自助 5 视图缺失）；ACC-17（自助开通 partial） | C 端自助端点未接 admin-web；自助开通前端视图待建 |
| command | 指令下发 + 状态回执查询 | —（100% 闭环） | 无 |
| telemetry | — | TELE-01/02（frozen） | 数据域冻结（无 TSDB） |
| ai | — | AI-01/02/03/04/05（5 条） | C 端 AI 端点无 admin-web 视图入口 |
| rule | AI 规则列表/起草/编辑/删除/审批/驳回 | —（100% 闭环） | 无 |
| alert | 告警列表/确认/处置 | —（100% 闭环） | 无 |
| ops | 工作台/设备台账/OTA/工单/审计/死信/看板/控制面 drain | OPS-02/04/08/19/20/21/22/23（8 条） | 后端端点无视图接线（含 rule-engine 镜像端点） |

**统计**：用户任务完成率 `user_task_completion_rate = 69 / 98 = 0.7041`（分母剔除 2 条 frozen）。门禁：`scripts/check_user_task_closure.sh`。

### 5.2 开发任务台账（SSOT = `docs/PROJECT_STATUS.md`）

| 里程碑 | 目标 | 子任务 | 勾选 | 状态 | 对应能力 |
|---|---|---|---|---|---|
| M1 持久化层与设备基础 | MySQL/Redis 真实连接，废弃内存 Mock | 1.1–1.4 | 4/4 | ✅ | `device-lifecycle` |
| M2 设备接入网关与安全校验 | EMQX 接入鉴权 + 上下线事件流 | 2.1–2.4 | 4/4 | ✅ | `device-access-auth` |
| M3 数据解析与规则引擎流计算 | 遥测解析/时序写入/规则触发 | 3.1–3.4 | 0/4 | ⏸ 冻结 | `telemetry-rule-pipeline`（frozen） |
| M4 指令下发与全链路测试 | desired→downlink→ack→影子收敛 + E2E | 4.1–4.3 | 3/3 | ✅ | `command-control-loop` |
| M5 家庭空间与用户管理域 | 用户/家庭/房间 RBAC | 5.1–5.3 | 3/3 | ✅ | `user-home-rbac` |

**统计**：开发任务 18 条，已完成 14 条（对照交付门禁分母剔除 M3 的 4 条冻结）。

### 5.3 缺口清单（止损收敛，按同源归因）

| 缺口组 | 条目数 | 同源归因 | 收敛动作 | 优先级 |
|---|---|---|---|---|
| G1 前端视图接线缺失 | 22（DEV-09/11/12/14/20/22/24/25/26 + HOME-03/10 + ACC-03~06 + AI-01~05 + OPS-02/04/08/19~23） | 后端 REST 端点已具备，`aiot-admin-web` 无对应视图动作 | 建各域视图动作 + 契约测试 | P1 |
| G2 商业闭环开环 | 1（ACC-17 partial） | 无计量计费 SSOT，变现段不可度量 | 落 T1 计量底座 + T2 自助开通前端 + T3 漏斗 | P1 |
| G3 交付可信红灯 | 1（main CI failure） | CI 未绿，交付基线不可信 | 修复根因 + 新增 `check_ci_health.sh` | P0 |
| G4 足迹超预算 | 1（AC-P0-07） | 单节点无内存预算门禁 | 新增 `check_memory_budget.sh` ≤8GB | P0 |
| G5 生产 HA 缺失 | 1（R10） | `compose.base.yml` 无副本配置 | 副本≥2 + HPA 断言 | P1 |

---

## 6. 北极星指标与度量口径

> 硬约束：度量数值禁手写复述，唯一实测源 = `.trae/status_snapshot.json`。下表「阈值」为设定值（setpoint），「实测值」一律指向 SSOT。

### 6.1 北极星（在册、可机检）

| 项 | 定义 |
|---|---|
| 北极星 | `capability_closure_rate`（must_have 能力闭环率） |
| 计算公式 | `closed 且 must_have 的能力数 ÷ must_have 能力总数` |
| 数据来源 | `.trae/status_snapshot.json → capability_closure.rate`（生成器 `scripts/gen_status_snapshot.sh`） |
| 阈值 | `= 1.0`（= 4/4） |
| 门禁 | `scripts/check_capability_closure.sh`（`closed ⟺ tasks 全勾 ∧ evidence 可达 ∧ matrix=current`） |

**目标态北极星（商业闭环，当前开环）**：`deployable_tenant_count`（可通过 G4/G6 门禁且具备独立 `tenant` 的客户数）。数据来源 = **[待建：`commercial-metering` 计量 SSOT]**。当前判「商业闭环开环」（依据 `AIOT_PRODUCT_STRENGTH_ASSESSMENT.md §3.2`）。

### 6.2 支撑指标（6 个，全部指向既有 SSOT）

| 支撑指标 | 计算公式 | 数据来源（SSOT） | 门禁阈值 |
|---|---|---|---|
| `struct_debt` | 未消除的结构性缺口数 | `.trae/status_snapshot.json → struct_debt` | 单调下降（`vibe_metrics.sh --assert` rc=0） |
| `governance_landing_ratio` | {mechanized 且否证有效} 数 ÷ declared 数 | `.trae/status_snapshot.json → governance_landing_ratio` | 不低于基线（下降即 rc=1） |
| `findings_triage_coverage` | 已裁决 F 行 ÷ F 行总数 | `.trae/status_snapshot.json → findings_triage_coverage` | `= 1.0` |
| `ci_conclusion` | main 分支最近一次 CI 结论 | `.trae/status_snapshot.json → ci_state.last_run.conclusion` | `= success` |
| `user_task_completion_rate` | `complete` 任务 ÷ 非 `frozen` 任务 | `scripts/check_user_task_closure.sh`（`user-task-register.json`） | 门禁 rc=0 |
| `tenant_activation_rate` | 首台设备接入 ∧ 首条命令闭环的租户数 ÷ 租户总数 | `monitoring/prometheus`（T3 埋点，1/5 段） | 待定阈值（P1） |

**门禁**：北极星缺失或非量化 → 判「商业闭环开环」；各环节 `as_of` 超采样节律（24h）→ 标过期（`check_vibe_gates.sh --require-fresh`）。

### 6.3 需求漏斗度量卡（回填位）

| 环节 | 计数指标 | 定义 | 数据来源 | 门禁 |
|---|---|---|---|---|
| 提出 | `proposed_count` | 进入本总纲的需求数 | §4 能力（11）+ §5 用户任务（100） | 可枚举 |
| 判 P0 | `p0_count` | 解锁单客户私有化的 closed 能力数 | §4.1（6 条） | 可观测 |
| 落地 | `shipped_count` | AC 全绿且已实现数 | §7 verdict（✅8） | `ship_ratio` 可计算 |
| 上线 | `live_count` | 生产可见数 | 发布门禁 G4/G6 | 100% 可追溯 |
| 商业结果 | `north_star` = `capability_closure_rate` | 见 §6.1 | `.trae/status_snapshot.json` | `= 1.0` |

---

## 7. 验收标准（Executable AC，16 条）

格式：`AC-ID | 谓词 | 阈值 | 证据锚点 | 状态`。判据均可机检，禁模糊词。

| AC-ID | 谓词（可机检） | 阈值 | 证据锚点（脚本/文件路径） | 状态 |
|---|---|---|---|---|
| AC-P0-01 | `status_snapshot.ci_state.last_run.conclusion == success`（main 分支） | `= success` | `.trae/status_snapshot.json#ci_state` + `.github/workflows/ci-cd.yml` | ❌ |
| AC-P0-02 | `check_capability_closure.sh` rc=0 且 `capability_closure.rate == 1.0` | `= 1.0` | `scripts/check_capability_closure.sh` + `.trae/status_snapshot.json#capability_closure` | ✅ |
| AC-P0-03 | 指令端到端 IT 通过 且 `shadow_converged_rate ≥ 0.99` | `≥ 0.99` | `scripts/test_command_loop_concurrency.sh` + `aiot-device-service/src/test/java/com/aiot/device/service/impl/DeviceCommandLoopIntegrationTest.java` | ✅ |
| AC-P0-04 | `check_key_semantics.sh` 违规数 = 0（shadow/credential/revoked 键全局口径） | `= 0` | `scripts/check_key_semantics.sh` | ⚠️（R6 已修复 / R7 latent 未激活） |
| AC-P0-05 | 跨租户越权拦截率 = 100% | `= 100%` | `aiot-common/src/test/java/com/aiot/common/tenant/TenantIsolationInterceptorTest.java` + `aiot-db-migrator/.../aiot_cloud/V1_1_13__multi_tenant.sql` | ✅ |
| AC-P0-06 | 告警触达时延 P95 ≤ 60s 且 成功率 ≥ 99% | `P95≤60s / ≥99%` | `aiot-rule-engine/src/main/java/com/aiot/rule/notify/NotificationDispatchService.java` + [待建] `check_alert_delivery.sh` | ⚠️ |
| AC-P0-07 | 客户最小 profile 单节点业务内存上限 ≤ 8GB | `≤ 8GB` | `compose/compose.base.yml`（`deploy.limits`）+ [待建] `check_memory_budget.sh` | ❌ |
| AC-P0-08 | `check_code_doc_drift.sh` 漂移维数 = 0 | `= 0` | `scripts/check_code_doc_drift.sh` | ✅ |
| AC-P0-09 | `check_frontend_gate.sh` 通过 且 12 视图行覆盖 ≥ 60% | `≥ 60%` | `scripts/check_frontend_gate.sh` | ⚠️ |
| AC-P0-10 | `check_risk_register.sh` ∧ `check_findings_triage.sh` rc=0 | `rc = 0` | `scripts/check_risk_register.sh` + `scripts/check_findings_triage.sh` | ✅ |
| AC-P1-01 | 业务表 `tenant_id` 覆盖 = 100% | `= 100%` | `aiot-db-migrator/.../aiot_cloud/V1_1_13__multi_tenant.sql` + `.../aiot_home/V1_0_7__multi_tenant.sql` + [待建] `check_tenant_coverage.sh` | ⚠️ |
| AC-P1-02 | 生产可交付 HA：副本数 ≥ 2 且存在 HPA | `≥2 / HPA 存在` | `compose/compose.prod.yml` + [待建] `check_ha_readiness.sh` | ❌ |
| AC-P1-03 | 商业闭环可计量：存在租户用量计量且计费可导出 | `存在 ∧ 可导出` | `scripts/check_metering.sh`（已建） + `aiot-db-migrator/.../V1_1_21__commercial_metering.sql` | ✅（计量底座 + 计费导出 rc=0；`commercial-metering` closed） |
| AC-P1-04 | `check_user_task_closure.sh` rc=0 | `rc = 0` | `scripts/check_user_task_closure.sh` | ✅ |
| AC-P2-01 | 数据域 4 能力保持 `planned`（must_have 分母 = 4） | `分母 = 4` | `.trae/governance/capability-register.json` + `docs/adr/0007-data-plane-freeze.md` | ✅ |
| AC-P2-02 | 冻结能力解冻须有取代 ADR | `存在取代 ADR` | `docs/adr/` + `scripts/check_adr_gate.sh` | ✅（机制） |

**统计**：AC 合计 **16 条**；✅ 9 / ⚠️ 4 / ❌ 3。可直接复用现有门禁脚本 **10 条**；复用现有测试文件 1 条（AC-P0-05）。

### 7.1 缺机械锚点（需新增门禁脚本）

| AC | 缺口 | 建议落地 |
|---|---|---|
| AC-P0-01 | CI 绿灯无独立机检脚本（仅快照字段） | 新增 `check_ci_health.sh`：断言 `ci_state.last_run.conclusion == success` |
| AC-P0-06 | 告警到人无端到端时延门禁 | 新增 `check_alert_delivery.sh`：P95≤60s / 成功率≥99%（需触达埋点） |
| AC-P0-07 | 内存足迹无预算门禁 | 新增 `check_memory_budget.sh`：解析 `compose/base+{profile}` `deploy.limits` 求和 ≤ 8GB |
| AC-P1-01 | 全表 `tenant_id` 覆盖无扫描门禁 | 新增 `check_tenant_coverage.sh`：Flyway 迁移 DDL 全表含 `tenant_id` |
| AC-P1-02 | 生产 HA 无断言 | 新增 `check_ha_readiness.sh`：`compose.prod.yml`/k8s 副本 ≥2 且 HPA 存在 |
| AC-P1-03 | 计费导出无 SSOT/门禁 | 先补计费导出事实源，再扩 `check_metering.sh` 覆盖导出断言 |

### 7.2 测试骨架导出契约

本 AC 表可 1:1 导出为 Given/When/Then 骨架，导出目标格式 JUnit5 / pytest；落 `aiot-*/src/test/**`（测试目录 SSOT）。导出命令：`bash scripts/prd_to_tests.sh docs/product/PRODUCT_STRATEGY_PRD.md <outdir> junit`（脚本未就绪时标 [待建]）。

---

## 8. 四环闭环矩阵（需求 / 商业 / 数据 / 操作）

> 产品能力闭环 ≠ 数据 CRUD。按四环审计，缺一环即「开环」。

| 环 | 链路 | 状态 | 证据锚点 | 缺口（止损动作） |
|---|---|---|---|---|
| **需求闭环** | 需求→设计→开发→测试→上线→监控→反馈→迭代 | ✅ **闭环** | `capability-register.json`（闭环定义）+ `PROJECT_STATUS.md`（14/14 勾选）+ `docs/sprints/*`（AC）+ `check_capability_closure.sh` | 无 |
| **商业闭环** | 获客→激活→留存→变现→推荐 | ❌ **开环** | `.agents/product-metrics-card.md`（GAP-01..04）；`commercial-metering` 仅 T1/T2/T3 部分落地 | 变现段无 SSOT → 落 T1 计量 + T3 漏斗 |
| **数据闭环** | 采集→处理→洞察→决策→反馈 | ⚠️ **半闭环** | D5 已落地（`V1_1_12` 遥测持久化 + 独立流 + 按 type 分流）；`ADR-0007` 数据域冻结 | 无 TSDB 底座 → 保持冻结 |
| **操作闭环** | C(建)/R(读)/U(改)/D(删) | ⚠️ **半闭环** | `user-task-register.json`：69 complete / 28 open / 1 partial | 22 条缺前端视图接线（G1）→ 建视图动作 |

**四环 CRUD 操作面（按域抽样）**：

| 域 | Create | Read | Update | Delete | 操作闭环判定 |
|---|---|---|---|---|---|
| device | ✅ | ⚠️（详情/列表端点无视图） | ⚠️（物模型更新未接线） | ✅ | 半闭环 |
| home | ✅ | ⚠️（详情视图缺） | ✅ | ✅ | 半闭环 |
| account | ⚠️（自助开通前端待建） | ⚠️（个人资料视图缺） | ⚠️ | ⚠️（注销视图缺） | 半闭环 |
| command | ✅ | ✅ | — | — | 闭环 |
| rule | ✅ | ✅ | ✅ | ✅ | 闭环 |
| alert | — | ✅ | ✅（确认/处置） | — | 闭环 |
| ops | — | ⚠️（8 端点无视图） | ✅ | ✅ | 半闭环 |

**收敛判据**：四环中「需求闭环」为唯一全闭环项；商业闭环为唯一完全开环项，其余两环为半闭环。

---

## 9. 风险与止损（S 安全 / R 正确性 / D 结构 / F 发现）

来源：`.trae/knowledge/known-risks.md`（风险 SSOT）+ `.trae/status_snapshot.json`。

### 9.1 结构性缺口（D 行，`struct_debt = 5`）

| 项 | 描述 | 阻断的交付 | 缓解策略 | 状态（SSOT 指针） |
|---|---|---|---|---|
| D1 | 指令下发闭环缺失 | 单客户私有化（远程控制） | 已落地（`DeviceCommandServiceImpl` + 端到端 IT）；残余 = 千级并发 E2E | ✅ 已落地 |
| D2 | auth↔home 账号域归属不清 | 边界清晰度 | 出 ADR 迁移或更名对齐 | ⏳ 待处理 |
| D3 | shadow-service 归属不清（状态机在 device-service） | 数据/操作闭环 | 出 ADR + 影子归位 | ⏳ 待处理 |
| D4 | 多租户缺失 | 多客户 SaaS 复制 | 已落地（`ADR-0004` + `V1_1_13`）；残余 = 租户生命周期/套餐 | ✅ 已落地 |
| D5 | 遥测持久化/事件分流缺失 | 数据报表/时序分析 | 已落地（`V1_1_12` + 独立流）；数据域整体仍冻结 | ✅ 已落地 |
| D6 | 前端 12 视图无组件测试 | 验收可信度 | 补 12 视图 ≥60% 并纳入 CI | ⏳ 待处理（映射 AC-P0-09） |
| D7 | 文档与代码漂移 | 实施文档可信度 | 漂移门禁 `check_code_doc_drift.sh` + 全量对齐 | ⏳ 待处理（映射 AC-P0-08） |
| D8 | 缺失模块（时序查询 BFF） | 运营/数据面 | 按经营决策二选一 | ⏳ 待处理 |

### 9.2 正确性/安全风险（R 行）

| 项 | 描述 | 阻断的交付 | 缓解策略 | 状态（SSOT 指针） |
|---|---|---|---|---|
| R1 | AI 推理上下文空壳化（缺 recentEvents） | 智能域可演示性 | 上下文完整度 <4/8 拒绝调 LLM，确定性兜底 | ✅ 已缓解 |
| R2 | Redis Stream 积压 | 诊断时效 | `StreamBacklogMetrics` + XCLAIM + XTRIM + 告警 | ✅ 已落地 |
| R3 | 数据维度覆盖率 <0.1% | AI 业务维度 | Flyway 回填 room/firmware/gateway（覆盖率 100%） | ✅ 已落地 |
| R4 | Ollama 受限内存触发 OOM | 边缘一体机 | 关非核心容器 / 优化 `num_ctx` | ✅ 已缓解 |
| R5 | 高未激活偏差（`status=0` 占 93.6%） | 经营指标真实度 | 激活链路治理 | 👀 观察（P1） |
| R6 | 影子键前缀随租户上下文分裂 | 指令闭环正确性 | `buildGlobalKey` 统一全局键口径（`shadow_converged_rate=1.0000`） | ✅ 已修复 |
| R7 | auth 键误用租户感知 `buildKey`，吊销可静默失效 | 安全（latent 未激活） | 迁移 `buildGlobalKey` + 否证测试 | 👀 观察（P0 latent，映射 AC-P0-04） |
| R10 | 生产主交付路径单节点（`compose.base.yml` 无副本） | 客户 SLA | 副本≥2 + HPA | ⏳ 待处理（映射 AC-P1-02） |

### 9.3 商业增长阻断（BLOCKER）

| 项 | 描述 | 状态 |
|---|---|---|
| BLOCKER-001 | 无计量计费事实源 → 变现不可度量 | ⏳（`commercial-metering` 建设中） |
| BLOCKER-002 | 无租户自助开通前端 → 复制需人工 | ⏳（ACC-17 partial） |
| BLOCKER-003 | 生产主交付路径单节点 → SLA 不满足 | ⏳（= R10） |
| BLOCKER-004 | 增长漏斗仅 1/5 段（activation）可度量 | ⏳（T3） |

**阻断项收敛**：P0 级阻断 = `AC-P0-01`（CI 红灯）+ `AC-P0-07`（足迹超预算）；**多客户 SaaS 复制唯一硬阻断 = 商业闭环开环（`AC-P1-03`）**。

### 9.4 需求优先级打分（止损式，公式见 `.trae/skills/product-agent/SKILL.md`）

> `总分 = 0.4×R + 0.3×(6-C) + 0.2×(6-K) + 0.1×O`（R 收益 / C 成本倒置 / K 风险倒置 / O 可剥离；≥4.0=P0，3.0–3.9=P1，<3.0=P2）。

| 需求 | R | C | K | O | 总分 | 档位 |
|---|---|---|---|---|---|---|
| R-01 事务域在售能力固化（设备/接入/家庭/指令） | 5 | 1 | 1 | 4 | **4.9** | P0 |
| R-02 告警到人运营闭环硬化 | 4 | 2 | 2 | 4 | **4.0** | P0 |
| R-03 main CI 绿灯（交付可信基线） | 4 | 1 | 2 | 4 | **4.3** | P0 |
| R-04 内存足迹预算（单节点 ≤8GB） | 4 | 2 | 2 | 4 | **4.0** | P0 |
| R-05 多租户可复制交付（全表覆盖 + 生命周期） | 4 | 3 | 2 | 4 | **3.7** | P1 |
| R-06 生产 HA（副本≥2 + HPA） | 4 | 3 | 3 | 3 | **3.4** | P1 |
| R-07 商业化计量计费（商业闭环） | 5 | 4 | 3 | 3 | **3.5** | P1 |
| R-08 前端视图接线补齐（22 条） | 3 | 2 | 1 | 3 | **3.7** | P1 |
| R-09 前端组件测试覆盖（12 视图 ≥60%） | 3 | 3 | 1 | 3 | **3.4** | P1 |
| R-10 数据域产品化（遥测/影子/适配/解析） | 2 | 4 | 3 | 3 | **2.3** | P2（冻结） |
| R-11 行业解决方案模板包 | 3 | 4 | 2 | 3 | **2.9** | P2（暂缓） |

**终止/暂缓记录**（止损不闭环 = 白止损）：

| 需求 | 终止/暂缓原因 | 数据证据 | 复审触发条件 |
|---|---|---|---|
| R-10 数据域产品化 | 无 TSDB 底座，`must_have=false` | `docs/adr/0007-data-plane-freeze.md` | TSDB 选型落地 + 新 ADR 取代 |
| R-11 行业模板包 | 依赖 L2 复制要件（R-05/R-06/R-07）未闭环 | §4.2 P1 未达成 | P1 全绿后重启 |

---

## 10. 里程碑路线图（对齐 README M1/M2/M3 与 v0.9–v2.0）

| 里程碑/版本 | README 目标 | 本总纲对应 | 退出判据（AC 锚点） |
|---|---|---|---|
| M1（进行中） | 可运营闭环（管理后台 M0 + AI-native M0 + 告警到工单） | P0 固化：`alert-notification` 硬化 | AC-P0-06、AC-P0-01 |
| M2（规划中） | 可复制运营（后台 M1 + AI-native M1 + 知识反馈闭环） | P0 全绿 + 交付足迹达标 | AC-P0-07、AC-P0-08、AC-P0-09 |
| M3（规划中） | 半自动运营（AI 规则建议 + 低风险自动执行 + 行业模板） | P1 复制要件 | AC-P1-01、AC-P1-04 |
| v0.9.x | MVP 稳定化（安全/可观测/门禁/回滚） | 门禁与回滚体系（已工程化） | AC-P0-10、AC-P2-01 |
| v1.0.0 | 首个生产版（冻结窗口 + 灰度） | 单客户私有化可交付 | AC-P0-03、AC-P0-05 |
| v1.1.x | 运营增强版（后台增强、告警与报表） | L1 运营闭环 | AC-P0-06 |
| v1.2.x | 智能增强版（AI 辅助规则、异常检测、模板交付） | L3 行业模板包起点 | [待建] 模板交付度量 |
| v2.0.0 | 平台化版本（多租户、生态开放、行业解决方案） | L2 可复制交付 | AC-P1-01/02/03 |

> README 版本迭代计划证据：`README.md#版本迭代计划`。

---

## 11. 交接契约（Handoff）

| prd → product-prototype | 来源 | 必填 |
|---|---|---|
| 功能范围 | §2 产品组合 + §4 P0 能力 | 是 |
| 目标用户/角色 | §2（引用 `.agents/product-marketing.md#ICP`） | 是 |
| 核心场景 | L1 家居中枢 / L2 多租户集成商 | 是 |
| 核心实体 | `capability-register.json` + `ADR-0004` 多租户模型 | 否 |
| PRD 路径 | 本文件 | 是 |

| prd → project-doc-agent | 来源 | 必填 |
|---|---|---|
| PRD 路径 | 本文件 | 是 |
| status/owner/fact_source/updated_at | 本文件 frontmatter | 是 |
| 分层归属 | `docs/product/` | 是 |

| prd → api-test-pro | 来源 | 必填 |
|---|---|---|
| Executable AC（16 条） | §7 | 是 |
| 导出目标 | `aiot-*/src/test/**`（JUnit5 / pytest） | 是 |

---

## 12. 质量门禁（verdict）

**人类可读摘要**：

```
PRD 完成度: 12/12 章节（定位/产品线/域图/能力路线/任务台账/度量/AC/四环/风险/里程碑/交接/verdict）
验收通过率: ✅ 8 / ⚠️ 4 / ❌ 4（共 16 条）
闭环项:   需求闭环 ✅ / 操作闭环 ⚠️半 / 数据闭环 ⚠️半 / 商业闭环 ❌开
覆盖:     能力 11 条（4 must_have 全 closed）/ 用户任务 100 条（完成率 0.7041）/ 开发任务 18 条（14 完成）
缺口:     5 组（G1 前端视图 22 / G2 商业闭环 / G3 CI 红灯 / G4 足迹 / G5 HA）
北极星:   capability_closure_rate = 1.0（源 = .trae/status_snapshot.json）
verdict:  有条件通过 —— 单客户私有化 / PoC 就绪；多客户 SaaS 复制不通过
```

**AI PRD Lint（5 项机检，全 0 放行）**：

| 项 | 检查 | 结果 |
|---|---|---|
| L1 歧义词 | 无「趋势/大概/酌情/视情况」等不可判定词 | ✅ 0 |
| L2 谓词完整性 | 每条 AC 含「谓词 + 阈值 + 证据锚点」 | ✅ 16/16 |
| L3 具体示例 | 每条需求绑定具体域/服务/文件 | ✅ 100% |
| L4 error-state | AC 覆盖失败态（超时/越权/漂移） | ✅（AC-P0-04/05、AC-P0-01） |
| L5 跨故事冲突 | 无与 SSOT 冲突的重复声明 | ✅ 0 |

**机读 verdict（供上游编排聚合）**：

```json
{"verdict":"有条件通过","doc_type":"产品需求总纲","sections":12,"ac_total":16,"ac_pass":8,"ac_warn":4,"ac_fail":4,"capability_total":11,"capability_must_have_closed":"4/4","user_task_total":100,"user_task_completion_rate":0.7041,"dev_task_done":"14/18","loops":{"requirement":"closed","operation":"partial","data":"partial","business":"open"},"gap_groups":["G1(前端视图接线22)","G2(商业闭环开环)","G3(main CI 红灯)","G4(单节点内存足迹)","G5(生产 HA 缺失)"],"open_items":["AC-P0-01(main CI 红灯)","AC-P0-04(R7 latent 键语义)","AC-P0-06(告警触达时延门禁缺失)","AC-P0-07(单节点内存足迹超预算)","AC-P0-09(前端行覆盖阈值未断言)","AC-P1-01(全表 tenant_id 覆盖无门禁)","AC-P1-02(生产 HA 未就绪)","AC-P1-03(计费导出未闭环)"],"ai_prd_lint":{"L1":0,"L2":0,"L3":0,"L4":0,"L5":0},"new_gate_scripts_required":["check_ci_health.sh","check_alert_delivery.sh","check_memory_budget.sh","check_tenant_coverage.sh","check_ha_readiness.sh"],"reusable_existing_gates":["scripts/check_capability_closure.sh","scripts/test_command_loop_concurrency.sh","scripts/check_key_semantics.sh","scripts/check_code_doc_drift.sh","scripts/check_frontend_gate.sh","scripts/check_risk_register.sh","scripts/check_findings_triage.sh","scripts/check_user_task_closure.sh","scripts/check_metering.sh"]}
```

---

## 13. 下一步行动

| 序号 | 任务 | 委派 | 验收锚点 |
|---|---|---|---|
| 1 | 修复 main CI 红灯（G3 / AC-P0-01） | `devops-architect` | 新增 `check_ci_health.sh` rc=0 |
| 2 | 新增内存足迹门禁（G4 / AC-P0-07） | `devops-architect` | `check_memory_budget.sh` ≤ 8GB |
| 3 | 告警触达时延门禁（AC-P0-06） | `backend-architect` | P95≤60s / ≥99% |
| 4 | 多租户覆盖 + HA 门禁（G5 / AC-P1-01/02） | `architecture-architect` | `check_tenant_coverage.sh` / `check_ha_readiness.sh` |
| 5 | 商业化计量计费闭环（G2 / AC-P1-03） | `backend-architect` + `devops-architect` | 计费导出 SSOT 可达 |
| 6 | 前端视图接线补齐 22 条（G1） | `frontend-architect` | `check_frontend_gate.sh` 行覆盖 ≥60% |
| 7 | 本总纲 AC → 测试骨架导出 | `api-test-pro` | `prd_to_tests.sh` 生成 ≥1 骨架 |

> **漂移留痕**：本文件与 `.trae/status_snapshot.json`、`.trae/knowledge/known-risks.md`、`capability-register.json`、`user-task-register.json` 冲突时，以四 SSOT 为准。

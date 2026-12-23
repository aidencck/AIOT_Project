---
owner: market-team
updated_at: 2026-12-23
source_ref: marketing/00-anchor/anchoring-card.md + docs/product/AIOT_PRODUCT_STRENGTH_ASSESSMENT.md + .trae/governance/capability-register.json + docs/wiki/capability-matrix.md + README.md
scope: AIOT Cloud · 多租户 AIoT 平台底座（B 端主轴）｜AIoT 智能家庭网关（C 端样板形态）
edition: v2（战略增强：主轴收口 / TAM-SAM-SOM / ICP 分层 / 竞争壁垒 / 商业模式 / GTM 合规）
---

# 市场定位 SSOT（唯一信源 · 禁第二份）

> 本文件是 AIOT Cloud 市场口径的**唯一信源**。下游内容 / 可见性 / 增长件只允许引用本件，禁自创口径。
> 事实分层：`[已核实]` = 可回溯到仓库证据；`[行业公开]` = 外部公开来源（附 URL）；`[待核实]` = 待客户回填。
> 硬约束：所有数值类宣称须能回指下方 Messaging 的 Evidence 列或锚定卡 §3；红线词命中即内容不合格。

## 升级说明（v2 战略增强 · 仅增量）

> **本版为增量增强**：既有 `## ICP` / `## Positioning` / `## Messaging` / `## Voice` / `## Competitors` 五节**内容保持不变**（未改动既有已核实卖点 P1–P8）。
> **新增章节**：战略主轴收口 / 市场规模（TAM-SAM-SOM）/ ICP 分层 / 竞争壁垒 / 商业模式与定价假设 / GTM 与出海合规。

| 升级点 | 章节 | 变更类型 |
|---|---|---|
| 三叙事冲突裁决 + 唯一产品身份（双轨） | `## 战略主轴收口` | 新增 |
| TAM/SAM/SOM + 可复核估算公式 | `## 市场规模` | 新增 |
| Tier-1/Tier-2 客户分层 | `## ICP 分层` | 新增（对既有 ICP 增强，不替换） |
| 4 条已成立壁垒 + 3 条待投入壁垒 | `## 竞争壁垒` | 新增 |
| 4 条变现路径 + 计量计费前置缺口 | `## 商业模式与定价假设` | 新增 |
| 渠道 + 出海合规能力映射 | `## GTM 与出海合规` | 新增 |
| `scope` 收口为双轨、新增 `edition` | frontmatter | 变更 |

## 战略主轴收口（Strategy Spine）

> 本节收口项目中并存的**三套产品叙事**，给出对外**唯一产品身份**。所有下游（content / visibility / growth）以本节结论为准。

### 三叙事冲突裁决

| 叙事 | 出处 | 现状定性 | 冲突点 | 裁决 |
|---|---|---|---|---|
| 硬件侧：智能制冰机（IceMaker 0-1） | `AIoT_IceMaker_Product_Definition.md` | 硬件产品定义，原方案「接涂鸦 Tuya 平台」（§2 调研结论「推荐作为首选」） | 涂鸦=本项目**替代/竞品对象**，用涂鸦承载制冰机 = 自废平台主轴 | 制冰机降级为**首个垂直 Design Partner 样板**；「接涂鸦」结论**作废**，改由本项目自研平台承载 |
| 营销侧：AIoT 智能家庭网关（Smart Home Hub） | `marketing/00-anchor/anchoring-card.md` §1/§4 | 对外按 C 端 Hub 包装；硬件 SKU/协议/价格仍 [待核实] | 仓库**无硬件**、无 C 端 App（仅 `aiot-admin-web` 后台）；硬件未定型即承诺 Hub 身份**有夸大风险** | Hub 收口为**样板形态/参考实现**，硬件定型前只承诺**软件/平台能力** |
| 平台侧：可复制交付的行业 AIoT PaaS | `README.md` Endgame + `AIOT_PRODUCT_STRENGTH_ASSESSMENT.md` | 平台终局；当前产品力 2.4/5.0，多客户 SaaS 复制不达标 | 与「当前交付形态仅 PoC/单客户私有化」存在**承诺-交付差** | 定为**对外唯一产品身份（B 端主轴）**，但对外话术须**按交付形态分级**，不得越过能力边界 |

### 唯一产品身份（双轨，主轴在 B 端）

- **B 端主轴（对外主体）**：多租户 AIoT 平台底座 —— 承载设备接入、影子收敛、告警运营的可复制交付底座。
  - **CN**：AIOT Cloud 是面向中小集成商与物业科技的**多租户 AIoT 平台底座**，以「可量化可靠性（`shadow_converged_rate=1.0000` / `p95=342.847ms`）+ SQL 层多租户隔离 + 不丢消息事件流」为差异化；**智能家庭网关是其首个样板落地形态，而非独立硬件产品线**。
  - **EN**：AIOT Cloud is a **multi-tenant AIoT platform foundation** for SMB integrators and property-tech operators, differentiated by **exportable reliability** (`shadow_converged_rate=1.0000`, `p95=342.847ms`), **SQL-layer tenant isolation**, and **no-loss event streaming**; the **smart home hub is its first reference deployment, not a standalone hardware line**.
- **C 端样板（切入口）**：AIoT 智能家庭网关 = 该底座的**样板场景与品牌参照**，用于演示与内容叙事，非独立 SKU 承诺（硬件 [待核实]）。
- **Design Partner 样板**：智能制冰机 = **首个垂直行业样板**，验证「设备接入 → 影子收敛 → 告警到人」链路；**不采用涂鸦**（涂鸦为替代/竞品对象）。

### 冲突点清单（供客户/下游知悉）

1. 制冰机文档的「接涂鸦平台」建议与本项目自研平台定位**直接互斥** → 已作废。
2. 网关叙事的硬件 SKU / 协议组合 / 价格全部 [待核实] → 硬件未定型前，外发物料禁止承诺硬件规格。
3. `README.md` Endgame 的「多租户 PaaS」与当前产品力 2.4/5.0 的交付边界冲突 → 对外须声明交付形态（PoC ✅ / 单客户私有化 ⚠️ / 多客户 SaaS ❌），见 `docs/product/AIOT_PRODUCT_STRENGTH_ASSESSMENT.md §0.2`。

## ICP

| 维度 | 主画像（Primary） | 次画像（Secondary） |
|---|---|---|
| 行业 | 智能家居终端消费者（自住建/装修升级） | 中小 IoT 集成商 / 物业科技运维 |
| 规模 | 单户 20–120 台智能设备 | 50–2,000 户的园区/公寓/连锁门店 |
| 角色 | 家庭技术决策者（DIY 极客、自动化爱好者、Matter 尝鲜者） | 集成商方案工程师、物业 CTO / 运维负责人 |
| 核心痛点 | 多品牌设备割裂、网关并发一多就掉线、指令下发无回执「开了不知道开没开」、断网即失控 | 多租户数据混用风险、设备接入无签名可被伪造、事件丢消息、缺乏可观测与 SLA 证据 |
| 购买触发 | 新增 Matter/Thread 设备后旧网关不兼容；一次「指令未生效」事故；搬家/装修重置全屋 | 投标被要求提供多租户隔离与可靠性证据；一次消息丢失导致的运维事故 |
| 排除对象 | 只买单设备、无中枢诉求的轻度用户 | 追求纯本地离线、拒绝任何云端的极客（交 Home Assistant 生态） |

## Positioning

**CN**：面向「家里已有 20 台以上多品牌智能设备、被网关掉线与指令无回执反复折磨」的**家庭技术决策者**（并为中小集成商提供同构的多租户版本），**AIoT 智能家庭网关**是一款**以「千级并发 + 端到端可验证」为核心的家庭中枢**，提供**影子收敛可量化、命令闭环有回执、多租户 SQL 层强隔离**的确定性体验；不同于 Aqara M3 靠「多协议桥接做加法」、SmartThings 靠「云依附做便利」、Home Assistant 靠「开源做自由度」，我们**因为把可靠性做成了可导出的指标**（`shadow_converged_rate=1.0000`、`p95=342.847ms`）而让「协同是否真的生效」第一次变成可验证事实。

**EN**: For **home-tech decision makers with 20+ multi-brand devices who keep losing devices to gateway dropouts and missing command receipts** (and for SMB integrators needing the same in a multi-tenant form), **AIoT Smart Home Hub** is a **home hub built on verifiable concurrency and end-to-end command closure**, delivering **quantified shadow convergence, acknowledged command loops, and SQL-layer-enforced tenant isolation** — unlike Aqara M3 (protocol-additive bridging), SmartThings (cloud-dependent convenience), or Home Assistant (open-source freedom), because we **turn reliability into an exportable metric** (`shadow_converged_rate=1.0000`, `p95=342.847ms`).

## Messaging

- **Value proposition**: 一网关，全屋智联 —— 让「协同是否生效」从玄学变成可导出的指标（One Hub. Whole-Home Intelligence. — reliability you can measure, not just claim）。

- **Pillar 1｜千级并发 + 端到端命令闭环，可靠性可量化** `[已核实]`
  - Evidence: `shadow_converged_rate=1.0000`、`p95=342.847ms`，desired→下发→ack→影子收敛全链路（锚定卡 §3 P1/P7；来源 `docs/wiki/capability-matrix.md`）。

- **Pillar 2｜多租户 SQL 层强制隔离 + 家庭角色细粒度权限** `[已核实]`
  - Evidence: `tenant` 表 + 全表 `tenant_id` + `TenantLineInnerInterceptor` 在 SQL 层强制隔离（P2）；`OWNER/ADMIN/MEMBER` 家庭 RBAC（`@RequireHomeRole` + Redis 缓存，P5）。

- **Pillar 3｜设备安全接入 + 可靠事件流不丢消息** `[已核实]`
  - Evidence: EMQX 5.x HTTP Auth，`HMAC_SHA256(DeviceId, DeviceSecret)` 签名认证（P3）；Redis Stream consumer group + ACK + pending 回收 + DLQ（P4）。

- **Pillar 4｜默认可观测 + 一键配网，运维有据** `[已核实]`
  - Evidence: Actuator + Micrometer + Prometheus 指标可导出（P8）；`POST /api/v1/provision/token` 一键配网令牌（P6）。

## Voice

- Tone: 克制、工程可信、以证据说话（bench-driven）；不煽情、不夸张、不堆形容词；先给数字与来源，再给结论。
- 用词: 影子收敛、端到端命令闭环、可量化可靠性、多租户隔离、签名认证、可靠事件流、p95 延迟、一键配网、全屋智联、可观测
- 禁用词: 第一、永久、绝对、100% 安全、零缺陷、最强
- 句式规范: 结论必须可回指 Evidence；性能/安全宣称必带数值或证据链；中文物料避免「极致/顶级/完美」类无证据绝对化表述。

## Competitors

> `[行业公开]` 基线取自 2026 公开评测与厂商产品页；与我方差异点回指本件 Messaging。

| 竞品 | 定位 | 核心信息 | 声线 | 与我方差异点 |
|---|---|---|---|---|
| Aqara Hub M3 | 多协议桥接中枢（六原生射频：Zigbee 3.0/Thread/Matter/Wi-Fi/BT/IR），桥接 Alexa+Google+HomeKit+HA+SmartThings 五大生态 | 「最多协议、最广生态桥接」，约 $149.99 档；本地控制免费 | 功能导向、参数堆叠 | 我们不做「协议加法」，而把**可靠性与隔离做成可导出指标**（`shadow_converged_rate=1.0000`）；Aqara 生态兼容满分但跨生态编排仍依赖其云 |
| Samsung SmartThings（Aeotec Smart Home Hub 2） | 便捷型云中枢 | 「5,000+ 设备兼容、自动化更简单」，但云依附强 | 大众友好、生活化 | 我们以**端到端命令闭环 + Redis Stream 不丢消息**替代「云附属便利」；多租户 SQL 层隔离覆盖 B 端诉求 |
| Home Assistant（Green/Yellow） | 开源本地化中枢，隐私优先 | 「最强也最不精致」，本地 API、零云绑定 | 极客社区、参数极繁 | 我们不主打自由度，主打**开箱即得 + 可量化 SLA**；同时以多租户/签名接入补足 HA 缺失的 B 端能力 |
| Amazon Echo Hub | 墙面面板型中枢（8 吋触屏），Alexa 深度绑定 | 「墙装仪表盘」，价格约 $180 档 | 消费电子、语音助手导向 | 我们以**指标驱动可靠性 + 多租户隔离**对标其「面板体验」，且不绑定单一语音生态 |

**Source**:
- 5 Best Smart Home Hubs in 2026: Matter and Thread Compared — https://the-gadgeteer.com/2026/06/13/best-smart-home-hubs-2026/
- Best Smart Home Hubs 2026: 7 Compared, Local Control — https://www.smarthomeexplorer.com/guides/best-smart-home-automation-hubs-2026
- Best Smart Home Hub 2026: 8 Hubs Compared | Gladys Assistant — https://gladysassistant.com/best-smart-home-hub/
- Best Smart Home Hubs 2026: Alexa vs Google Home vs SmartThings — https://techsifted.com/roundups/best-smart-home-hubs-2026/

## 市场规模（TAM / SAM / SOM）

> **口径**：只对「软件/平台层」估值（本项目不产硬件）；硬件市场仅作**映射参照**，不直接计入 TAM。
> **事实分层**：`[行业公开]` 附 URL；口径分歧与占比假设 `[待核实]` 并给核实路径。**禁止拍脑袋数字**。

### 估算方法（可复核）

```
TAM = 全球 IoT 平台软件市场（USD，2026）× 100%
SAM = TAM × APAC 区域占比 × 中小集成商/物业科技细分占比
SOM = 单客户年化 ARPU × 首年可交付客户数（受交付形态约束，见 §竞争壁垒）
```

### TAM（全球 TAM · 软件/平台层）

| 口径 | 2026 估值 | CAGR | 来源 |
|---|---|---|---|
| IoT Platform 市场（窄口径：平台软件） | USD 17.6B | 12.7% | `[行业公开]` Grand View Research |
| IoT Platform 市场（窄口径） | USD 18.23B | 13.20% | `[行业公开]` Precedence Research |
| IoT Platform 市场（宽口径：含连接/应用使能） | USD 67.47B | 12.54% | `[行业公开]` Mordor Intelligence |
| 全球 IoT 总市场（最宽，含硬件/连接/服务） | USD 606.29B | 8.8% | `[行业公开]` MarketsandMarkets |

- **取用口径**：本项目 TAM 取**窄口径 IoT 平台软件** = **USD 17.6B–18.2B（2026）**；宽口径 67.47B 与 606.29B 仅作天花板参照。
- **口径分歧说明**：同一术语「IoT Platform」在 Mordor 与 Grand View 间差约 3.8 倍，差异源于是否计入 connectivity / 应用使能与服务——**引用时必须标源**，禁混用。
- 智能家居中枢硬件市场（2026 = USD 157.91B，12.31% CAGR，Mordor）`[行业公开]`：**不计入 TAM**（本项目不产硬件）；仅用于 C 端样板叙事的对照。

### SAM（可服务市场）

- **地理切片**：APAC 为 IoT 平台最快增长区（2026–2031 CAGR 13.67%，Mordor）`[行业公开]`；出海首选 APAC + EU。
- **客群切片**：中小 IoT 集成商（50–2,000 户项目）+ 物业科技运维 → 多租户 AIoT 平台底座。
- **SAM 数值** `[待核实]`（需 APAC 中小集成商细分报告）。
  - **核实路径**：IDC《Worldwide IoT Platform》区域细分 / 中国信通院《物联网平台白皮书》/ Gartner IoT platform 细分；回填公式 = TAM × APAC% × 中小集成商%。

### SOM（可获取市场 · bottom-up）

- **约束**：当前交付形态仅 **PoC ✅ / 单客户私有化 ⚠️ / 多客户 SaaS ❌**（产品力 2.4/5.0，`AIOT_PRODUCT_STRENGTH_ASSESSMENT.md §0.2`），故 SOM 受「单客户私有化可交付客户数」硬约束。
- **SOM 公式**：`SOM = 单客户年化 ARPU × 首年可交付客户数`；两项均 `[待核实]`。
  - **首年可交付上限约束**：单节点全栈需 ≥16 GB RAM（业务内存上限 ≈9.75 GB），无 HA → 首年聚焦有限单客户私有化交付，具体家数 `[待核实]`。
- **核实路径**：以首批 Design Partner（如制冰机样板）实际 ARPU 与交付周期回填。

### Source
- IoT Market Size, Share & Forecast 2026–2032 — https://www.marketsandmarkets.com/Market-Reports/internet-of-things-market-573.html
- Internet of Things (IoT) Platform Market — https://www.mordorintelligence.com/industry-reports/internet-of-things-platform-market
- IoT Platform Market Size & Trends — https://www.grandviewresearch.com/industry-analysis/iot-platform-market-report
- IoT Platforms Market — https://www.precedenceresearch.com/iot-platforms-market
- Smart Home Hub Market Size & Share Outlook to 2031 — https://www.mordorintelligence.com/industry-reports/smart-home-hub-market

## ICP 分层（客户分层细化）

> 在既有主/次画像（`## ICP`）基础上做 Tier 分层；**预算 / CAC 为假设，须回填**（`[待核实]`），本表给**结构与假设区间**而非结论数字。

| 层 | 客户 | 单项目预算假设 | 决策链（角色序列） | CAC 假设 | 依据 |
|---|---|---|---|---|---|
| **Tier-1（优先投入）** | 中小 IoT 集成商（50–2,000 户的园区/公寓/连锁门店项目） | `[待核实]`（假设区间：中六位至七位人民币/项目） | 方案工程师 → 技术负责人 → 采购/财务 | `[待核实]`（假设：高接触直销，周期 3–6 月） | 产品力盘点 §0.2「单客户私有化 ⚠️ 有条件达标」 |
| **Tier-2（次优）** | 物业科技 / 区域智慧园区运营商 | `[待核实]` | 运维负责人 → CTO → 年度预算审批 | `[待核实]`（假设：长周期，需 SLA 证据） | 同上；需可观测/SLA 证据（`alert-notification` 已闭环） |
| **Excluded** | 追求纯本地离线且拒绝云端的极客；只买单设备的轻度用户 | — | — | — | 交 Home Assistant 生态（见 `## ICP` 排除对象） |

- Tier-1 决策链与 CAC 假设须以**首批 3–5 家集成商访谈**回填（核实路径：Design Partner 访谈纪要）。
- Tier-2 的 SLA 诉求对应能力：`alert-notification`（已闭环）、可观测基线（已闭环）、HA（**未满足**，见 §竞争壁垒 M7）。

## 竞争壁垒（Moat）

> 只列**可由仓库证据量化**的壁垒；区分「当前已成立」与「需投入才成立」。禁把未落地能力列为壁垒。

### 当前已成立（有仓库证据）

| # | 壁垒 | 量化锚点 | 证据 |
|---|---|---|---|
| M1 | **可量化可靠性基线**（bench-driven 差异化） | `shadow_converged_rate=1.0000`、`p95=342.847ms`（千级并发 E2E 实测） | `docs/wiki/capability-matrix.md`（指令下发闭环行）`[已核实]` |
| M2 | **SQL 层多租户强制隔离**（非仅应用层过滤） | 全表 `tenant_id` + `TenantLineInnerInterceptor` + JWT claim | `V1_1_13__multi_tenant.sql`、`TenantIsolationInterceptorTest.java`、`docs/adr/0004-multi-tenant-isolation.md` `[已核实]` |
| M3 | **设备签名接入 + 不丢消息事件流** | `HMAC_SHA256(DeviceId, DeviceSecret)`；Redis Stream consumer group + ACK + pending 回收 + DLQ | `docs/PROJECT_STATUS.md` 2.2；`capability-matrix.md`（事件流行）`[已核实]` |
| M4 | **产品-技术匹配治理**（能力闭环可机器判定） | `capability_closure_rate`；must_have 能力 4/4 闭环 | `.trae/governance/capability-register.json`、`scripts/check_capability_closure.sh` `[已核实]` |

### 需投入才成立（当前缺口，非现成壁垒）

| # | 拟建壁垒 | 现状缺口 | 投入动作 |
|---|---|---|---|
| M5 | **多客户 SaaS 复制壁垒** | 产品力 2.4/5.0；无计量计费；商业闭环开环 | 计量计费 + 套餐 + 多租户运营（见 `## 商业模式与定价假设`） |
| M6 | **行业场景模板壁垒**（Design Partner 沉淀） | 仅制冰机 1 个样板，无模板库 | 制冰机样板 → 抽象为可复制行业模板 |
| M7 | **交付轻量化壁垒**（边缘一体机） | 业务内存上限 ≈9.75 GB；无 HA；Ollama CPU 推理 OOM（R4） | 场景裁剪 + 内存预算（目标单节点 ≤8 GB，见产品力盘点 §4.2） |

- **护城河结论**：当前壁垒集中在「**技术可验证性**」（M1–M4），属实但**易被模仿**（均为基础设施最佳实践）；真正的**商业护城河（复制成本 × 计量变现）尚需投入才成立**（M5–M7）。

## 商业模式与定价假设（Monetization）

> **前置结论**：当前**无计量计费**（无租户级变现链路），商业闭环**完全开环**（`docs/product/AIOT_PRODUCT_STRENGTH_ASSESSMENT.md §3.2`）。**计量计费是所有订阅/增值路径的硬前置，未落地前仅可做一次性私有化交付。**

| 路径 | 计价单位 | 毛利结构假设 | 关联能力（capability-register） | 前置缺口 |
|---|---|---|---|---|
| **一次性私有化 License** | 按环境 / 项目 | 软件占比高，实施人力为主成本 `[待核实]` | `device-lifecycle`、`device-access-auth`、`user-home-rbac`、`command-control-loop`（must_have 4/4 已闭环） | 无（当前唯一可交付路径） |
| **订阅 SaaS（多租户）** | 按租户 / 月 | 高毛利，随规模摊薄 `[待核实]` | `multi-tenant-isolation`（已闭环） | **无计量计费** + 多客户 SaaS 复制不达标（产品力 2.4） |
| **软硬一体（网关 / 边缘一体机）** | 按设备 / 台 | 硬件毛利低，靠云服务续费 `[待核实]` | 硬件足迹 ≈9.75 GB；Ollama CPU 推理 OOM | 硬件 SKU 未定型；内存超预算 |
| **增值服务（告警 / 运维 / 模板）** | 按事件 / 席位 / 月 | 高毛利 `[待核实]` | `alert-notification`（已闭环）、可观测基线（已闭环） | **无计量计费**；无套餐 |

- **变现前置缺口（P0）**：计量计费（usage metering + billing）—— `capability-register` 中**尚无对应能力项** → 需新增能力单元并纳入门禁。
- 定价假设（单价 / ARPU）全部 `[待核实]`，核实路径：Design Partner 试点报价 + 竞品（见 `## Competitors`）价带对照。

## GTM 与出海合规（Go-To-Market & Compliance）

### 渠道策略（B 端为主）

| 渠道 | 适用 | 关键动作 | 依赖能力 |
|---|---|---|---|
| **B 端直销** | Tier-1 集成商 | 架构演示（`aiotctl` G0–G7）、多租户能力清单 | 可观测基线、多租户隔离（已闭环） |
| **集成商 / 渠道** | Tier-2 物业 / 园区 | 提供**可剥离交付包** + 行业模板 | 交付轻量化（M7，**需投入**） |
| **开源社区** | 技术影响力 / 引流 | 借鉴 HA 生态，开放部分模块 | 边界解耦（可剥离） |
| **C 端内容 / 电商** | 网关样板叙事 | **仅硬件定型后启用** | 硬件 SKU `[待核实]` |

### 出海合规项 → 需落地的产品能力

| 合规项 | 适用区域 | 需落地的产品能力 | 现状 |
|---|---|---|---|
| **GDPR** | EU | 数据主体权利（删除/导出）、处理记录、DPA | 无（需落地） |
| **PIPL** | 中国 | 个人信息处理告知同意、出境评估 | 无（需落地） |
| **数据跨境** | 跨境传输 | 数据驻留 / 区域隔离（region 维度） | 多租户已闭环，**region 维度缺** `[待核实]` |
| **本地化** | 各区域 | 语言、时间/计量本地化、区域化 EMQX 部署 | 部分（admin 后台）`[待核实]` |

- **合规前置**：出海首站建议 **APAC + EU**；未落地数据驻留与数据主体权利前，**禁止在 EU 处理个人数据**。
- 关联能力缺口：`region` 维度隔离、数据主体权利（删除/导出）、密钥托管 → 需纳入 `capability-register` 并挂门禁。

## 交接契约（Handoff）

| 下游 | 必填字段 | 来源 |
|---|---|---|
| market-team-content | SSOT 路径、Voice（用词/禁用词）、ICP、Messaging | 本节各章 |
| market-team-visibility | SSOT 路径、ICP/Positioning、Competitors | 本节各章 |
| market-team-growth | SSOT 路径、ICP/购买触发、Messaging | 本节各章 |

> 唯一信源校验：市场口径仅本文件一份；若发现第二份 → 判「口径漂移」，收敛为单源。

# 阶段零 · 项目锚定卡（Marketing Anchor Card）

> owner=creative-team | created=2026-12-23 | 主体=AIoT 智能家庭网关（AIoT Smart Home Hub）
> 用途：本卡是本次全部营销物料的**事实与口径 SSOT**。所有文案/卖点/数值须回指本卡。
> **红线**：本卡严格区分【已核实事实】（引用仓库源）与【产品设定·待核实】（创意假设，须客户回填）。

## 1. 产品与品牌

| 项 | 值 | 来源 |
|---|---|---|
| 产品名（CN） | AIoT 智能家庭网关 | 定位推导 |
| 产品名（EN） | AIoT Smart Home Hub | 定位推导 |
| 品牌 | AIOT Cloud | `README.md` |
| 主标语（CN） | 一网关，全屋智联 | 创意 |
| 主标语（EN） | One Hub. Whole-Home Intelligence. | 创意 |
| 副标语 | 由 AIOT Cloud 平台驱动 / Powered by the AIOT Cloud Platform | `README.md` |
| 类目 | 智能家居中枢 / Smart Home Hub | — |
| SKU | `AIOT-HUB-001`（[待核实] 正式 SKU） | 设定 |

## 2. 视觉 tokens（品牌色，取自仓库主题变量）

| Token | 值 | 来源 |
|---|---|---|
| 主色 primary | `#0f172a`（深海军蓝） | `README.md` mermaid themeVariables |
| 强调 accent | `#38bdf8`（科技青） | 同上 |
| 成功 success | `#22c55e`（信号绿） | 同上 |
| 背景 bg | `#020617` | 同上 |
| 字体意象 | 等宽/工程感（JetBrains Mono 提示） | 同上 |

## 3. 已核实事实（卖点唯一合法来源 · 逐条可追溯）

| # | 卖点（CN） | 卖点（EN） | 数值/证据 | 来源 |
|---|---|---|---|---|
| P1 | 千级设备并发接入，指令闭环影子收敛 100% | 1,000-device concurrency, 100% shadow convergence | `shadow_converged_rate=1.0000`，`p95=342.847ms` | `docs/wiki/capability-matrix.md` |
| P2 | 多租户 SQL 层强制隔离 | Multi-tenant isolation enforced at SQL layer | `tenant` 表 + 全表 `tenant_id` + `TenantLineInnerInterceptor` | `docs/wiki/capability-matrix.md` |
| P3 | 设备安全接入（签名认证） | Secure device onboarding (signed auth) | EMQX 5.x HTTP Auth，`HMAC_SHA256(DeviceId, DeviceSecret)` | `README.md` / `PROJECT_STATUS.md` 2.2 |
| P4 | 可靠事件流（不丢消息） | Reliable event stream (no message loss) | Redis Stream consumer group + ACK + pending 回收 + DLQ | `docs/wiki/capability-matrix.md` |
| P5 | 家庭角色细粒度权限 | Fine-grained home RBAC | `OWNER / ADMIN / MEMBER`（`@RequireHomeRole` + Redis 缓存） | `PROJECT_STATUS.md` 5.3 |
| P6 | 一键配网令牌 | One-token provisioning | `POST /api/v1/provision/token` | `docs/wiki/capability-matrix.md` |
| P7 | 端到端指令闭环 | End-to-end command loop | desired→下发→ack→影子收敛 | `docs/wiki/capability-matrix.md` |
| P8 | 可观测基线（指标可导出） | Observable by default | Actuator + Micrometer + Prometheus | `docs/wiki/capability-matrix.md` |

> **合规约束**：文案禁止使用未在本表出现的绝对化广告语（如「第一」「永久」「100% 安全」）。数值类宣称必须对应本表 `数值/证据` 列。

## 4. 产品设定（创意假设 · 须客户回填，标 [待核实]）

| 项 | 设定值 | 状态 |
|---|---|---|
| 硬件形态 | 立式圆柱家庭网关（深色 + 青环指示灯） | [待核实] |
| 无线协议 | Zigbee / Matter / Thread / Wi-Fi（组合待定） | [待核实] |
| 有线接口 | 1×WAN / 2×LAN / USB（待定） | [待核实] |
| 尺寸 / 重量 | [待核实] | [待核实] |
| 供电 | DC 适配器 [待核实] | [待核实] |
| 配色 | 主：深海军蓝 `#0f172a`；点缀：科技青 `#38bdf8` | 设定 |
| 价格 / 上市 | [待核实] | [待核实] |

## 5. 语言与渠道口径

| 项 | 值 |
|---|---|
| 语言 | **中英双语**（每物料给 CN + EN 两版文案） |
| 渠道 | 电商（Amazon/淘宝）、短视频社媒（抖音/Reels/Shorts）、应用商店（App Store/Google Play）、B2B 官网/技术内容 |
| 合规基线 | 主图纯白底无叠加；商店素材无 alpha；出海需合规与本地化留痕 |

## 6. 锚定卡自检（防漂移）

- [x] 所有卖点可追溯到 §3 来源列（无自创口径）。
- [x] 视觉颜色取自仓库主题变量（非杜撰）。
- [x] 未核实项统一标 `[待核实]`，未伪装为事实。
- [x] 输出目录与命名遵循 `10-images / 20-video / 30-app-assets`。

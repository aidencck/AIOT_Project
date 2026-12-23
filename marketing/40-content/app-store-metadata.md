---
title: "AIOT Cloud App · 应用商店元数据（App Store / Google Play）"
channel: docs
target_persona: 家庭技术决策者（App 端配网与全屋控制）
cta: 前往应用商店下载并完成一键配网
source_ref: marketing/00-anchor/anchoring-card.md#3
status: review
---

# 应用商店元数据 · AIOT Cloud（中英双语）

> 渠道：App Store（iOS）+ Google Play（Android）。声线回指 `.agents/product-marketing.md` `## Voice`。
> 配套素材：`marketing/30-app-assets/`（app-icon / feature-graphic / ios-01~03 / android-01~03）。

## 一、App Store（iOS）

| 字段 | 中文（zh-CN） | English (en-US) |
|---|---|---|
| App 名称（≤30） | AIOT Cloud | AIOT Cloud |
| 副标题（≤30） | 全屋智联中枢 | Whole-Home Intelligence Hub |
| 促销文本（≤170） | 一网关，全屋智联。千级设备并发下影子收敛率 1.0000，指令闭环有回执。 | One Hub. Whole-Home Intelligence. 1.0000 shadow convergence with acknowledged command loops. |
| 关键词（≤100） | 智能家居,网关,配网,全屋智联,Matter,Zigbee,IoT,中枢,自动化,多设备 | smart home,hub,matter,zigbee,thread,iot,automation,gateway,whole home,concurrency |

**描述（Description）**

**中文**

用 AIOT Cloud 把你的全屋设备收进一个可信中枢。

- 一键配网：`POST /api/v1/provision/token` 生成配网令牌，手机端几步完成接入。
- 指令闭环：每条指令走完「期望 → 下发 → 回执 → 收敛」，开了就知道开没开。
- 可量化可靠性：千级设备并发压测下影子收敛率 1.0000、p95 延迟 342.847ms。
- 分级权限：家庭内 OWNER / ADMIN / MEMBER 三种角色，共享有边界。
- 安全接入：设备签名认证 HMAC_SHA256(DeviceId, DeviceSecret)。

**English**

Bring your whole home into one trustworthy hub with AIOT Cloud.

- One-token provisioning: generate a pairing token at `POST /api/v1/provision/token` and onboard devices in a few taps.
- Command loop: every command runs desired → dispatched → acked → converged, so "turn it on" is never a guess.
- Measurable reliability: shadow convergence rate 1.0000 at p95 latency 342.847 ms under a 1,000-device concurrency run.
- Role-based access: OWNER / ADMIN / MEMBER within a home, with a clear sharing boundary.
- Signed onboarding: HMAC_SHA256(DeviceId, DeviceSecret) device identity.

## 二、Google Play（Android）

| 字段 | 中文（zh-CN） | English (en-US) |
|---|---|---|
| 应用名称（≤30） | AIOT Cloud | AIOT Cloud |
| 简短说明（≤80） | 一网关，全屋智联；指令闭环有回执，千级设备稳定并发。 | One Hub. Whole-Home Intelligence. Acked command loops, stable at 1,000+ devices. |
| 完整说明 | 见上方 App Store 描述（中文） | See App Store description (English) |
| Feature Graphic | `marketing/30-app-assets/feature-graphic.jpg`（1024×500） | 同左 |
| 应用图标 | `marketing/30-app-assets/app-icon.jpg`（1024×1024，无 alpha） | 同左 |

## 三、商店素材对应表

| 素材 | 文件 | 规格 |
|---|---|---|
| 应用图标（iOS+Android） | `marketing/30-app-assets/app-icon.jpg` | 1024×1024 · 无 alpha |
| Feature Graphic（Play） | `marketing/30-app-assets/feature-graphic.jpg` | 1024×500 |
| iOS 截图 1–3 | `marketing/30-app-assets/ios-01~03.jpg` | 1206×2622（6.7"） |
| Android 截图 1–3 | `marketing/30-app-assets/android-01~03.jpg` | 1080×1920 |

## 四、合规与红线

- 描述中不出现无证据的夸大表述；性能数值回指锚定卡 §3。
- 截图首图须带非空文案（已满足）；商店素材不得含 alpha 通道（已满足）。
- `[H]` 商店首图文案与截图顺序需按 ASO 人工复核；iOS 截图为 6.7" 单规格，上架前需按当前 App Store 要求的全机型规格补齐。

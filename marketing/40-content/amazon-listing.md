---
title: "AIoT 智能家庭网关 · 电商商品页（Amazon / 淘宝）"
channel: landing
target_persona: 家庭技术决策者（DIY 极客 / 自动化爱好者）
cta: 加入首发预售名单，锁定首发权益
source_ref: marketing/00-anchor/anchoring-card.md#3
status: review
---

# 电商商品页文案 · AIoT 智能家庭网关（AIoT Smart Home Hub）

> 声线回指 `.agents/product-marketing.md` `## Voice`；数值回指锚定卡 §3（P1–P8）。
> 渠道：Amazon（EN）/ 淘宝（CN）。合规：不用无证据的夸大表述，数值类宣称均带证据。

## 一、主标题（Title）

- **CN（淘宝，≤60 字符）**：AIoT 智能家庭网关 · 千级设备并发 · 端到端命令闭环 · 多租户隔离 · 全屋智联中枢
- **EN（Amazon，≤200 字符）**：AIoT Smart Home Hub — 1,000-Device Concurrency, Verified Command Loop, Multi-Tenant Isolation | Whole-Home Intelligence Hub

## 二、五点描述（Bullet Points）

**EN（Amazon）**

1. **VERIFIED RELIABILITY, NOT GUESSWORK** — Shadow convergence rate 1.0000 with p95 latency 342.847 ms under a 1,000-device concurrency run. Every command walks the full loop: desired → dispatched → acked → converged.
2. **ISOLATION AT THE SQL LAYER** — A tenant table plus `tenant_id` on every table, enforced by a SQL interceptor. Fine-grained home roles: OWNER / ADMIN / MEMBER.
3. **SIGNED DEVICE ONBOARDING** — Device identity verified with HMAC_SHA256(DeviceId, DeviceSecret) over EMQX 5.x HTTP auth.
4. **RELIABLE EVENT STREAM, NO MESSAGE LOSS** — Redis Stream consumer groups with ACK, pending reclaim, and a dead-letter queue.
5. **OBSERVABLE AND EASY TO PAIR** — Actuator + Micrometer + Prometheus metrics out of the box; one-token provisioning via `POST /api/v1/provision/token`.

**CN（淘宝）**

1. **可靠性可验证**：千级设备并发下影子收敛率 1.0000、p95 延迟 342.847ms；每条指令走完「期望 → 下发 → 回执 → 收敛」全链路，开了就知道开没开。
2. **SQL 层强制多租户隔离**：`tenant` 表 + 全表 `tenant_id` + SQL 拦截器；家庭内 OWNER / ADMIN / MEMBER 分级权限。
3. **签名认证安全接入**：HMAC_SHA256(DeviceId, DeviceSecret) + EMQX 5.x HTTP Auth。
4. **事件流不丢消息**：Redis Stream 消费组 + ACK + pending 回收 + 死信队列，重连后自动补齐。
5. **默认可观测 + 一键配网**：Actuator / Micrometer / Prometheus 指标可导出；一键配网令牌 `POST /api/v1/provision/token`。

## 三、长描述（A+ / 详情）

**CN**

家里设备一多，网关就开始「掉线、延迟、指令没回执」——问题不在于你少买了一个桥，而在于**协同是否真的生效，过去根本没法验证**。

AIoT 智能家庭网关把可靠性做成了**可导出的指标**：在千级设备并发压测下，**影子收敛率 1.0000**（即所有期望状态最终都收敛到设备影子），**p95 延迟 342.847ms**。这意味着「我说开灯，它真的开了」不再靠肉眼确认，而是有回执、有收敛、有数据可查。

面向中小集成商与物业场景，我们提供同一架构的**多租户版本**：租户隔离在 SQL 层强制生效（`tenant` 表 + 全表 `tenant_id` + 拦截器），设备接入走**签名认证**，事件流走 **Redis Stream + ACK + 死信队列**，从架构上消除「跨租户串数据」与「丢消息」两类事故。

**EN**

Once you pass a couple dozen devices, most hubs start dropping devices, lagging, or silently swallowing commands. The real problem is not that you are missing one more bridge — it is that **whether your home actually did what you asked has never been verifiable**.

AIoT Smart Home Hub turns reliability into an **exportable metric**: under a 1,000-device concurrency run it holds a **shadow convergence rate of 1.0000** (every desired state converges to the device shadow) at **p95 latency of 342.847 ms**. "Turn on the light" stops being a guess — it becomes an acknowledged, converged, measurable loop.

For SMB integrators and property operations, the same architecture ships as a **multi-tenant version**: isolation is enforced at the SQL layer (`tenant` table plus `tenant_id` on every table through a SQL interceptor), device onboarding is **signature-verified**, and events flow over **Redis Stream with ACK and a dead-letter queue** — structurally removing cross-tenant data bleed and message loss.

## 四、合规与红线

- 数值类宣称均回指锚定卡 §3（`shadow_converged_rate=1.0000`、`p95=342.847ms`），来源 `docs/wiki/capability-matrix.md`。
- 未使用无证据的夸大表述；硬件形态/协议/价格等未定项不在本品宣中声明。
- SKU `AIOT-HUB-001` 正式编号以发布时为准。
- `[H]` 主图文案与 A+ 版式需人工按渠道规范复核（字符数/首图规范）。

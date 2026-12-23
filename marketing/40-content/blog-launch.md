---
title: "产品发布博客 · 一网关，全屋智联：把可靠性做成可导出的指标"
channel: blog
target_persona: 家庭技术决策者 / 中小 IoT 集成商
cta: 阅读技术白皮书并预约架构演示
source_ref: .agents/product-marketing.md#Messaging
status: review
---

# 一网关，全屋智联：把「协同是否生效」做成可导出的指标

> 渠道：博客长文（中英双语）。论点与证据回指 `.agents/product-marketing.md` 与锚定卡 §3。

## 中文

### 问题：智能家居的痛点不是设备不够多，而是「无法验证」

当你家的智能设备超过二十台，跨品牌、跨协议的协同就开始变得脆弱：网关掉线、指令延迟、按了「开」却不知道到底开没开。这些现象背后是同一个结构性缺口——**协同是否真的生效，过去没有可验证的证据**。

### 我们的答案：把可靠性外置为指标

AIOT Cloud 的做法是把可靠性从「形容词」变成「可导出的指标」。在一次千级设备并发压测中，系统取得：

- **影子收敛率 1.0000**：所有期望状态最终都收敛到设备影子；
- **p95 延迟 342.847ms**：绝大多数指令在 343 毫秒内完成闭环。

所谓命令闭环，指的是每条指令都会走完「期望（desired）→ 下发 → 回执（ack）→ 收敛（converged）」四段。这意味着「我说开灯，它开了」不再依赖肉眼确认，而是有回执、有收敛、有数据可查。

### 面向集成商与物业：把隔离与可靠性做成架构默认

对中小集成商和物业运维而言，家庭版本之外还有同一架构的**多租户版本**：

- **SQL 层强制隔离**：`tenant` 表 + 全表 `tenant_id` + 拦截器，隔离在数据访问层生效，而非仅在应用层过滤；
- **分级权限**：家庭内 OWNER / ADMIN / MEMBER 三种角色，共享有边界；
- **签名接入**：设备身份以 HMAC_SHA256(DeviceId, DeviceSecret) 校验，配合 EMQX 5.x HTTP Auth；
- **不丢消息**：事件流走 Redis Stream 消费组 + ACK + pending 回收 + 死信队列；
- **默认可观测**：Actuator + Micrometer + Prometheus，指标可直接导出用于 SLA 对账。

### 结论

智能家居的下一阶段竞争，不在于谁支持更多协议，而在于谁能把「到底有没有生效」证明给用户看。AIOT Cloud 选择把这件事做成可导出的指标——一网关，全屋智联。

## English

### The problem: the pain is not "too few devices" — it is "no way to verify"

Once past twenty devices, cross-brand, cross-protocol coordination gets fragile: hubs drop devices, commands lag, and "turn it on" becomes a guess. Behind all of it is one structural gap — **whether the home actually did what it was told has never had verifiable evidence**.

### Our answer: externalize reliability as a metric

AIOT Cloud turns reliability from an adjective into an **exportable metric**. In a 1,000-device concurrency run, the system held:

- **Shadow convergence rate 1.0000** — every desired state converged to the device shadow;
- **p95 latency 342.847 ms** — the vast majority of commands closed their loop within 343 ms.

A command loop means every command runs the full path: **desired → dispatched → acked → converged**. "I told it to turn on" stops depending on eyeballing; it has a receipt, a convergence, and data you can query.

### For integrators and property operators: isolation and reliability as defaults

Beyond the home edition, the same architecture ships as a **multi-tenant version**:

- **SQL-layer isolation**: a `tenant` table plus `tenant_id` on every table enforced by an interceptor — isolation at the data layer, not just application filtering.
- **Role-based access**: OWNER / ADMIN / MEMBER within a home, with a clear sharing boundary.
- **Signed onboarding**: device identity verified via HMAC_SHA256(DeviceId, DeviceSecret) with EMQX 5.x HTTP auth.
- **No message loss**: Redis Stream consumer groups with ACK, pending reclaim, and a dead-letter queue.
- **Observable by default**: Actuator + Micrometer + Prometheus, exporting metrics for SLA reconciliation.

### Takeaway

The next phase of smart-home competition is not about supporting more protocols — it is about proving to users that things actually worked. AIOT Cloud makes that provable, and exportable: One Hub. Whole-Home Intelligence.

## 合规与红线

- 数值类宣称回指锚定卡 §3（`shadow_converged_rate=1.0000`、`p95=342.847ms`）。
- 不使用无证据的夸大表述；未定硬件/价格项不在本文声明。
- `[H]` 发布时间与渠道改写需人工终审；发布属外发动作，须经用户审批。

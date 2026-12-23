---
title: "B2B 官网落地页 · AIOT Cloud 全屋智能中枢"
channel: landing
target_persona: 中小 IoT 集成商 / 物业运维负责人
cta: 预约架构演示，获取多租户能力清单
source_ref: .agents/product-marketing.md#Positioning
status: review
---

# 官网落地页 · AIOT Cloud（B2B）

> 渠道：官网 / 技术内容。价值主张与支柱回指 `.agents/product-marketing.md` `## Messaging`；数值回指锚定卡 §3。

## Hero

- **H1（CN）**：把「全屋协同是否生效」变成可导出的指标
- **H1（EN）**：Turn "did the whole home actually work" into an exportable metric
- **Sub（CN）**：AIOT Cloud 是面向集成商与物业的多租户智能家居中枢。千级设备并发下影子收敛率 1.0000、p95 延迟 342.847ms，指令闭环有回执。
- **Sub（EN）**：AIOT Cloud is a multi-tenant smart-home hub for integrators and property operators. A 1.0000 shadow convergence rate at p95 342.847 ms across 1,000 devices, with every command acknowledged.
- **CTA 按钮**：预约架构演示 / Book an architecture demo

## 四大能力（Pillars + Evidence）

| 支柱 | 承诺 | 证据（可回指） |
|---|---|---|
| 可量化可靠性 | 千级并发 + 端到端命令闭环 | `shadow_converged_rate=1.0000`、`p95=342.847ms`（锚定卡 §3 P1/P7） |
| 多租户隔离 | SQL 层强制隔离 + 家庭 RBAC | `tenant` 表 + 全表 `tenant_id` + `TenantLineInnerInterceptor`；OWNER/ADMIN/MEMBER（P2/P5） |
| 安全接入与不丢消息 | 签名认证 + 可靠事件流 | HMAC_SHA256(DeviceId, DeviceSecret)（P3）；Redis Stream + ACK + pending 回收 + DLQ（P4） |
| 默认可观测 | 指标可导出，SLA 有据 | Actuator + Micrometer + Prometheus（P8） |

## 场景区块

- **公寓 / 园区多租户**：跨租户数据在 SQL 层隔离，运维可按租户导出可靠性指标。
- **连锁门店设备运维**：设备签名接入，事件流不丢消息，故障可追溯。
- **高端住宅整宅集成**：一键配网 + 指令闭环，交付即验收，减少返工。

## FAQ

**Q：能否只本地运行、不依赖云？**
A：核心链路（Rule-Engine / Shadow / MQTT-Adapter / Data-Parser）可本地部署；多租户与可观测能力可独立成服务。`[H]` 具体部署拓扑需按客户环境评估。

**Q：如何证明可靠性不是宣传口径？**
A：可靠性以指标形式导出（影子收敛率与 p95 延迟），可随发布门禁一并提供给客户核验。

**Q：多租户隔离做到什么层级？**
A：在 SQL 层通过 `tenant_id` 与拦截器强制生效，而非仅应用层过滤。

## 页脚 CTA

- 主 CTA：预约架构演示，获取多租户能力清单。
- 合规：不承诺未经验证的性能上限；所有数值均挂证据来源。
- `[H]` 官网版式/视觉与最终文案需人工终审；发布属外发动作，须经用户审批。

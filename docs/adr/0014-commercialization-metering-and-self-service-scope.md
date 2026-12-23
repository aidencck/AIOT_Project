# ADR-0014：商业化（计量/计费/订阅/自助开通）从「边界外冻结」转为「P0 建设范围」

| 项 | 内容 |
|---|---|
| 状态 | 已接受 |
| 日期 | 2026-12-23 |
| 决策人 | 架构治理（TL / 产品） |
| 关联风险 | 见 `.trae/knowledge/known-risks.md`（R8/R9/R10/R11，语义标签 BLOCKER-001..004） |
| 关联需求/PR | `.trae/governance/capability-register.json`（id=commercial-metering）；`docs/tasks/COMMERCIALIZATION_CORE_TASKS.md`（T1/T2/T3）；`.agents/product-metrics-card.md`（GAP-01..GAP-04） |
| 取代/被取代 | 收窄 ADR-0008（`docs/adr/0008-billing-out-of-scope.md`）：其「计费/计量/套餐边界外冻结」条款被本 ADR 部分取代，多客户 SaaS 复审触发条件已成立 |

## 背景与问题

决策前：ADR-0008 明确「计费 / 计量 / 套餐在系统中完全缺失」，将商业化链路**边界外冻结**，前提是「当前交付定位为单客户私有化 / PoC，无多客户计量诉求」。但产品战略已把交付形态推进到**可复制 SaaS**（`.agents/product-strategy.md` §0/§2.2/§3.1），商业闭环成为**唯一瓶颈**，ADR-0008 的复审触发条件（转 SaaS 多客户复制 / 按量计费诉求）**已成立**。

现状受阻的技术根因（BLOCKER，逐条含证据路径）：

- **BLOCKER-001 变现链路被显式冻结 → 无计量 → 无法定价 → 商增恒为 0**。证据：`docs/adr/0008-billing-out-of-scope.md`（「计费 / 计量 / 套餐能力在系统中完全缺失」）；`.trae/governance/capability-register.json` 无任何计量/计费能力条目；`.agents/product-metrics-card.md` §4 GAP-01/02/03 均标 `[待新增] commercial-metering`。
- **BLOCKER-002 无租户自助开通 → 每新增客户需人工开通 → 复制成本不降**。证据：`aiot-device-service/src/main/java/com/aiot/device/controller/TenantController.java:59-63`，`createTenant` 挂 `@RequirePlatformRole`（仅平台管理员可建租户），无自助注册入口。
- **BLOCKER-003 生产主交付路径单节点 → 客户 SLA 不满足**。证据：`compose/compose.base.yml`（`deploy` 仅 `resources.limits/reservations`，**无 `replicas`**）为无 HA 的单机路径；`k8s/helm/values-prod.yaml:20-31`（`replicas=3` + `hpa {minReplicas: 3, maxReplicas: 8}`）与 `k8s/helm/templates/services.yaml:197-224`（HPA 模板）证明 **HA 仅存在于 Helm 路径**，Compose 主交付路径无 HA。
- **BLOCKER-004 商业漏斗零埋点 → 增长不可观测 → 优化无靶点**。证据：`.agents/product-metrics-card.md` §2/§4，漏斗五段有 SSOT 段数 = 0/5，GAP-04（租户激活事件埋点）缺失；`.agents/product-strategy.md` §3.3 同口径。

不决策的代价：商业化长期「边界外冻结」，交付形态无法从「一次性私有化 License」推进到「订阅 SaaS」，营收天花板锁死在单客户规模；且「无计量/无自助开通/单节点」会被误读为欠交付，干扰门禁口径。

## 决策

**商业化（用量计量 / 计费 / 订阅套餐 / 租户自助开通）由「边界外冻结」转为「P0 建设范围」：新增能力 `commercial-metering` 并注册进能力 SSOT，按 T1（计量底座）→ T2（自助开通）→ T3（漏斗埋点）推进；ADR-0008 的冻结条款就商业域部分被本文取代，数据域冻结（ADR-0007）不变。**

- 范围变更声明：商业化能力由「范围外」升为「交付必备前置（planned，退出即重提升为 must_have）」。
- 门禁口径：`commercial-metering` 以 `must_have=false / planned=true / closed=false` 入册（避免阻塞存量交付门禁），待 T1 落地后重提升。
- 举证锚点：`capability-register.json` + 本文 + `docs/tasks/COMMERCIALIZATION_CORE_TASKS.md`。

## 备选方案

| 方案 | 说明 | 成本 | 风险 | 结论 |
|---|---|---|---|---|
| A（采纳） | 解冻并注册 `commercial-metering`，分 T1/T2/T3 建设；ADR-0008 部分取代 | 中 | 增加 DDL/接口面，须走 Flyway 与越权测试门禁 | 采纳：战略已推进到 SaaS，冻结前提消失，商增为唯一瓶颈 |
| B | 维持 ADR-0008 冻结，继续仅卖一次性私有化 | 低 | 复制成本不降、商增恒为 0、HA 缺失客户 SLA 不满足 | 否决：与 `.agents/product-strategy.md` §0「唯一瓶颈是商业闭环与 HA 复制要件」相悖 |
| C | 只做埋点（T3）不做计量底座（T1） | 低 | 变现链路仍缺失，漏斗「变现段」无 SSOT → Goodhart（埋点好看但无实际收入） | 否决：T3 依赖 T1 的计量事实源才有意义，单做埋点属以坏方式变好 |

## 影响面

| 维度 | 影响 | 需同步项 |
|---|---|---|
| 表结构 | 新增用量计量表 + 配额/套餐相关表（T1） | `aiot-db-migrator` Flyway（禁止直改生产库） |
| 服务职责 | `aiot-device-service`（租户自助开通，T2）；新增计量归属待定 | `.trae/knowledge/architecture-map.md` §1 + `scripts/lib/services.json`（AIOT-GEN 生成，禁手改） |
| 路由/接口 | T2 新增租户自助注册端点；须过网关鉴权 | Gateway `application.yml` + 前端 `api/*.ts` + 契约测试 |
| 事件/DTO | T3 新增租户激活事件；计量用量事件 | `edge/contracts/*.schema.json` + 全部消费者 |
| 前端 | 自助开通/订阅页（后续） | `aiot-admin-web/src/**` |
| 能力注册表 | 新增 `commercial-metering` 条目 | `.trae/governance/capability-register.json` + `docs/wiki/capability-matrix.md` |
| 风险台账 | 新增 R8–R11（BLOCKER-001..004） | `.trae/knowledge/known-risks.md` |

**边界类变更留痕（本 ADR 覆盖，供 `check_adr_gate.sh` 独立校验）**：

- T1 迁移（涉 DDL，边界类）：`aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_21__commercial_metering.sql`（三表 `usage_metering` / `tenant_plan` / `tenant_quota`，无外键 + utf8mb4 + 逻辑删除，对称 DROP 回滚）。
- T2 契约测试（越权边界类）：`aiot-device-service/src/test/java/com/aiot/device/controller/TenantControllerAuthContractTest.java`（自助开通端点授权契约 + 跨租户越权 100% 拦截）。

**后果（Consequences）**：
- 正：战略与交付形态对齐（可复制 SaaS）；商业化根因固化可机检（能力条目 + 门禁脚本 + 风险行）；HA 缺口被显式登记，避免「Compose 单节点」被当作可复制交付。
- 负：新增 DDL 面（需 Flyway + 人工审批，T1 不可逆）；自助开通引入新的鉴权/越权面（须守 `.cursorrules` 安全红线：DELETE/UPDATE 涉 `resourceId + homeId(tenantId)` 二次校验归属）。

## 落地子任务拆分

> 全文见 `docs/tasks/COMMERCIALIZATION_CORE_TASKS.md`。

1. **T1 计量底座**（不可逆，涉 DDL 需人工审批）：用量计量表 + 采集 + 配额，对应 GAP-01/02/03；交付门禁脚本 `scripts/check_metering.sh`（已建，`metering-guard` 接线）。验收：`bash scripts/check_metering.sh` rc=0 ∧ 计量表存在 ∧ GAP-01/02/03 evidence 可达。
2. **T2 租户自助开通**（可逆）：`TenantController` 增加自助注册/开通路径 + 跨租户越权测试用例。验收：跨租户越权用例 100% 拦截。
3. **T3 增长漏斗埋点**（可逆）：activation/租户激活事件埋点 + 接入 Prometheus，对齐 GAP-04。验收：漏斗五段有 SSOT 段数 ≥1。

## 回滚策略

- 能力条目回滚：删除 `capability-register.json` 的 `commercial-metering` 条目 + `docs/wiki/capability-matrix.md` 对应 planned 行，即回到「边界外冻结」语义（ADR-0008 恢复完整效力），无需回退既有交付资产。
- 数据面回滚：T1 的 Flyway 迁移以 `down` 脚本对称回退；计量表为新增表，`DROP` 不影响存量业务表。
- 取代链保留：本 ADR 对 ADR-0008 为**部分取代**，不改写 0008 历史；若复审再次冻结，以新 ADR 取代本文并保留链。
- 安全回滚：T2 自助开通端点可经 Feature 开关下线，回退到「仅平台管理员建租户」原状。

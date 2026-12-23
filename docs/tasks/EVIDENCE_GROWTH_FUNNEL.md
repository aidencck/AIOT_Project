# 增长漏斗埋点证据集（T3 · 获客/激活/留存 段）

> 用途：本文件为任务 T3（`docs/tasks/COMMERCIALIZATION_CORE_TASKS.md`）「增长漏斗埋点」的 **evidence 锚点**，
> 按 GAP-04（`.agents/product-metrics-card.md` §2/§4）逐条列出**可达**技术证据路径。证据均相对仓库根 `/Users/aiden/Projects/AIOT-java`。
> 依据：`docs/adr/0014-commercialization-metering-and-self-service-scope.md`（BLOCKER-004）、`docs/tasks/COMMERCIALIZATION_CORE_TASKS.md`（T3）。
> 验收谓词：漏斗五段有 SSOT 段数 ≥3（获客 `tenant_signup_total` ∧ 激活 `tenant_activation_rate` ∧ 留存 `tenant_retention_rate` 均可计算，源 Prometheus 指标存在）。
> 风险等级：可逆（埋点可关停，不影响业务正确性）。

## 1. 激活判据（对齐任务卡 T3）

某租户「**已激活**」⟺（且仅当）以下两件事**均发生**：

1. **首台设备接入** —— 该租户下第一台设备完成配网（`provisionDevice` 成功）；
2. **首条命令闭环** —— `desired → downlink → ack → 影子收敛`（`handleAck` 成功且 reported 回写使 delta 收敛为 0）。

实现保证「**每租户至多 +1**」：以位掩码记录两判据，仅当某次上报使状态由「未齐全」跃迁为「齐全」时计数一次，并用 `ConcurrentHashMap.compute` 保证并发去重。

## 2. 代码证据（可达）

| 组件 | 路径 | 说明 |
|---|---|---|
| 服务接口（可剥离边界） | `aiot-device-service/src/main/java/com/aiot/device/service/TenantActivationService.java` | 两个幂等上报入口 + `isActivated` 查询 |
| 服务实现 | `aiot-device-service/src/main/java/com/aiot/device/service/impl/TenantActivationServiceImpl.java` | 位掩码去重；`compute` 原子跃迁；可关停开关 `aiot.growth.activation.enabled`（默认 true） |
| Micrometer 指标组件 | `aiot-device-service/src/main/java/com/aiot/device/metrics/TenantActivationMetrics.java` | Counter `tenant_activation_total` + Gauge `tenant_activation_rate` |
| 租户总数来源（SPI） | `aiot-device-service/src/main/java/com/aiot/device/metrics/TenantTotalProvider.java` | 可替换/可测试；缺失 fail-open 为 0 |
| 默认总数来源 | `aiot-device-service/src/main/java/com/aiot/device/metrics/TenantRepositoryTotalProvider.java` | 从 `tenant` 主数据表计数（失败 fail-open 为 0） |
| 接入点 A：设备接入 | `aiot-device-service/src/main/java/com/aiot/device/service/impl/ProvisionServiceImpl.java`（`provisionDevice` 成功路径 → `markDeviceProvisionedSafely`） | 租户取自 `TenantContext`（网关 `X-Tenant-Id`） |
| 接入点 B：命令闭环 | `aiot-device-service/src/main/java/com/aiot/device/service/impl/DeviceCommandServiceImpl.java`（`handleAck` 成功路径 → `reportCommandLoopClosedSafely`） | 异步回执线程无租户上下文，按 `deviceId` 回查 `tenant_id` |
| 租户回查 SQL | `aiot-device-service/src/main/java/com/aiot/device/mapper/DeviceMapper.java`（`selectTenantIdByIdentity`） | `SELECT tenant_id FROM device_info WHERE ...` |
| 单测 | `aiot-device-service/src/test/java/com/aiot/device/service/impl/TenantActivationServiceTest.java` | 仅设备 / 仅命令 / 两者齐全 / 重复只计 1 / 并发去重 / 空白忽略 |

### 指标口径

- `tenant_activation_total`（Counter，Prometheus 同名字面量导出）：累计激活租户数，每租户至多 +1。
- `tenant_activation_rate`（Gauge）：`tenant_activation_total ÷ 租户总数`；**总数来源缺失/为 0 时 fail-open 为 0**（`TenantActivationMetrics#activationRate` 显式返回 0.0 并注释说明）。

## 2.1 获客段（`tenant_signup_total`）

**判据**：租户**成功创建**即计一次获客（每租户至多 +1，幂等复用不重复计）。

| 组件 | 路径 | 说明 |
|---|---|---|
| Micrometer 指标组件 | `aiot-device-service/src/main/java/com/aiot/device/metrics/GrowthFunnelMetrics.java` | Counter `tenant_signup_total`（获客）+ Gauge `tenant_retention_rate`（留存） |
| 接入点 A：平台创建 | `aiot-device-service/src/main/java/com/aiot/device/service/impl/TenantServiceImpl.java`（`createTenant` 成功尾部 → `markSignupSafely`） | 平台管理员创建租户 |
| 接入点 B：自助开通 | `aiot-device-service/src/main/java/com/aiot/device/service/impl/TenantServiceImpl.java`（`selfServiceCreateTenant` 新建路径 → `markSignupSafely`） | 幂等复用既有租户的早期返回不计数，避免重复计获客 |

**指标口径**：`tenant_signup_total`（Counter，Prometheus 同名字面量导出）= 累计新建租户数；`markSignupSafely` best-effort（依赖缺失/异常降级日志，不阻断租户创建主链路）。

## 2.2 留存段（`tenant_retention_rate`）

**判据**：续约率 = 未过期有效套餐租户数 ÷ 有效套餐租户总数（基于既有 `tenant_plan.effective_to`，**零 DDL**，不动表结构）。

| 组件 | 路径 | 说明 |
|---|---|---|
| 指标组件 | `aiot-device-service/src/main/java/com/aiot/device/metrics/GrowthFunnelMetrics.java` | Gauge `tenant_retention_rate` |
| 留存事实来源（SPI） | `aiot-device-service/src/main/java/com/aiot/device/metrics/TenantRetentionProvider.java` | 可替换/可测试（复用 `TenantTotalProvider` SPI 风格）；缺失 fail-open 为 0 |
| 默认留存来源 | `aiot-device-service/src/main/java/com/aiot/device/metrics/TenantPlanRetentionProvider.java` | 从 `tenant_plan` 计算：分母 = `status=1` 记录数；分子 = `status=1` 且 `effective_to` 为空或 `>= now`；查询异常 fail-open 为空快照 |

**指标口径**：`tenant_retention_rate`（Gauge）= `notExpired ÷ total`；**分母为 0 或事实源缺失时 fail-open 返回 0.0**（`GrowthFunnelMetrics#retentionRate` 显式返回 0.0d 并注释说明）。

## 3. Prometheus 接入证据（配置侧）

| 项 | 路径 | 说明 |
|---|---|---|
| 抓取任务 | `monitoring/prometheus/prometheus.yml`（job `aiot-device-service`，`metrics_path: /actuator/prometheus`，target `aiot-device-service:8081`） | 既有即已存在，仅确认（未改无关项） |
| Recording rule | `monitoring/prometheus/rules/aiot-recording-rules.yml`（`aiot:growth:tenant_activation_rate` / `aiot:growth:tenant_activation_total`；本次新增 `aiot:growth:tenant_signup_total` / `aiot:growth:tenant_retention_rate`） | 基于 `tenant_activation_rate` / `tenant_activation_total` / `tenant_signup_total` / `tenant_retention_rate` |
| 告警 | `monitoring/prometheus/alerts/aiot-observability-rules.yml`（group `aiot-growth-funnel` → `TenantActivationRateLow`；本次新增 `TenantRetentionRateLow`） | 低激活率 / 低留存率告警，阈值 0.2 可调（含注释） |
| 依赖 | `aiot-device-service/pom.xml`（`spring-boot-starter-actuator` + `micrometer-registry-prometheus`） | 既有即已存在，未新增 Maven 模块 |

## 4. 漏斗五段 SSOT 覆盖（机读说明）

`.agents/product-metrics-card.md` §2 定义漏斗五段：**获客 / 激活 / 留存 / 变现 / 推荐**，原覆盖为 `funnel_coverage = 0/5`（五段均无租户级可度量事实源）。

本次 T3 落 activation 段后覆盖为 1/5；再落获客/留存段后，机读覆盖口径更新为 **3/5**（activation + acquisition + retention）：

```
funnel_coverage: 1/5 -> 3/5
funnel_stages: {"acquisition": true, "activation": true, "retention": true, "monetization": false, "referral": false}
acquisition_ssot:
  metric: tenant_signup_total               # Counter：租户成功创建时 +1（Prometheus 同名字面量）
  code: aiot-device-service/src/main/java/com/aiot/device/metrics/GrowthFunnelMetrics.java
  emitters: [TenantServiceImpl.createTenant, TenantServiceImpl.selfServiceCreateTenant]
  recording_rule: monitoring/prometheus/rules/aiot-recording-rules.yml
activation_ssot:
  metric: tenant_activation_rate            # Prometheus 指标（源 = aiot-device-service /actuator/prometheus）
  numerator_metric: tenant_activation_total # Counter：累计激活租户数
  denominator_source: tenant 主数据表计数    # TenantRepositoryTotalProvider
  code: aiot-device-service/src/main/java/com/aiot/device/metrics/TenantActivationMetrics.java
  service: aiot-device-service/src/main/java/com/aiot/device/service/TenantActivationService.java
  recording_rule: monitoring/prometheus/rules/aiot-recording-rules.yml
  alert: monitoring/prometheus/alerts/aiot-observability-rules.yml
retention_ssot:
  metric: tenant_retention_rate             # Gauge：续约率 = 未过期有效套餐租户数 ÷ 有效套餐租户总数
  denominator_source: tenant_plan（status=1）计数        # TenantPlanRetentionProvider
  numerator_source: tenant_plan（status=1 ∧ effective_to 为空或 >= now）计数
  code: aiot-device-service/src/main/java/com/aiot/device/metrics/GrowthFunnelMetrics.java
  spi: aiot-device-service/src/main/java/com/aiot/device/metrics/TenantRetentionProvider.java
  provider: aiot-device-service/src/main/java/com/aiot/device/metrics/TenantPlanRetentionProvider.java
  fail_open: 分母为 0 或事实源缺失时返回 0.0
  recording_rule: monitoring/prometheus/rules/aiot-recording-rules.yml
  alert: monitoring/prometheus/alerts/aiot-observability-rules.yml
open_stages:
  monetization: 依赖 T1 计量计费事实源（本次已落 BillingService 定价/结算，段级 verdict 待变现口径）
  referral: 未落地——缺 CRM/推荐事实源（属外部依赖，非本仓可闭环）
as_of: 2026-12-23
```

> **口径边界**：本证据声明「获客 / 激活 / 留存」三段从无 SSOT 变为有 SSOT（可计算），**不声明**变现 / 推荐段已打通。
> - **变现段（monetization）**：本次已落计费定价与账单结算（见 `docs/tasks/EVIDENCE_COMMERCIAL_METERING.md`），但变现段级 verdict 仍以 `.agents/product-metrics-card.md` 为准。
> - **推荐段（referral）**：**未落地**——需要 CRM / 推荐事实源（邀请码、K-factor 等），属**外部依赖**，非本仓可独立闭环。

## 5. 验证命令（可复现）

```bash
# 编译（离线；失败可去掉 -o 重试一次）
mvn -q -pl aiot-device-service -am -DskipTests compile -o
# 单测（须全绿）
mvn -q -pl aiot-device-service -Dtest='TenantActivationServiceTest,TenantServiceImplTest' test -o
# 证据可检（须同时命中代码 + 配置）
grep -rn 'tenant_retention_rate\|tenant_signup_total' aiot-device-service monitoring
```

## 6. 回滚

- 激活段代码面：删除 `TenantActivationService`/`TenantActivationServiceImpl`/`TenantActivationMetrics`/`TenantTotalProvider`/`TenantRepositoryTotalProvider` 与两处接入点调用即可回退；不涉 DDL、不改共享 SSOT。
- 获客/留存段代码面（零 DDL，可逆）：删除 `metrics/{GrowthFunnelMetrics,TenantRetentionProvider,TenantPlanRetentionProvider}.java`，并移除 `TenantServiceImpl` 构造函数注入与 `markSignupSafely` 调用、移除两条 recording rule 与 `TenantRetentionRateLow` 告警即可；`tenant_plan` 表结构不变。
- 运行面：置 `aiot.growth.activation.enabled=false` 即可关停激活段埋点（业务主链路不受影响）。

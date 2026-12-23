# 增长漏斗埋点证据集（T3 · activation 段）

> 用途：本文件为任务 T3（`docs/tasks/COMMERCIALIZATION_CORE_TASKS.md`）「增长漏斗埋点」的 **evidence 锚点**，
> 按 GAP-04（`.agents/product-metrics-card.md` §2/§4）逐条列出**可达**技术证据路径。证据均相对仓库根 `/Users/aiden/Projects/AIOT-java`。
> 依据：`docs/adr/0014-commercialization-metering-and-self-service-scope.md`（BLOCKER-004）、`docs/tasks/COMMERCIALIZATION_CORE_TASKS.md`（T3）。
> 验收谓词：漏斗五段有 SSOT 段数 ≥1（activation 段 `tenant_activation_rate` 可计算，源 Prometheus 指标存在）。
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

## 3. Prometheus 接入证据（配置侧）

| 项 | 路径 | 说明 |
|---|---|---|
| 抓取任务 | `monitoring/prometheus/prometheus.yml`（job `aiot-device-service`，`metrics_path: /actuator/prometheus`，target `aiot-device-service:8081`） | 既有即已存在，仅确认（未改无关项） |
| Recording rule | `monitoring/prometheus/rules/aiot-recording-rules.yml`（`aiot:growth:tenant_activation_rate` / `aiot:growth:tenant_activation_total`） | 基于 `tenant_activation_rate` / `tenant_activation_total` |
| 告警 | `monitoring/prometheus/alerts/aiot-observability-rules.yml`（group `aiot-growth-funnel` → `TenantActivationRateLow`） | 低激活率告警，阈值 0.2 可调（含注释） |
| 依赖 | `aiot-device-service/pom.xml`（`spring-boot-starter-actuator` + `micrometer-registry-prometheus`） | 既有即已存在，未新增 Maven 模块 |

## 4. 漏斗五段 SSOT 覆盖（机读说明）

`.agents/product-metrics-card.md` §2 定义漏斗五段：**获客 / 激活 / 留存 / 变现 / 推荐**，原覆盖为 `funnel_coverage = 0/5`（五段均无租户级可度量事实源）。

本次 T3 落 activation 段后，机读覆盖口径更新为 **1/5**：

```
funnel_coverage: 0/5 -> 1/5
funnel_stages: {"acquisition": false, "activation": true, "retention": false, "monetization": false, "referral": false}
activation_ssot:
  metric: tenant_activation_rate            # Prometheus 指标（源 = aiot-device-service /actuator/prometheus）
  numerator_metric: tenant_activation_total # Counter：累计激活租户数
  denominator_source: tenant 主数据表计数    # TenantRepositoryTotalProvider
  code: aiot-device-service/src/main/java/com/aiot/device/metrics/TenantActivationMetrics.java
  service: aiot-device-service/src/main/java/com/aiot/device/service/TenantActivationService.java
  recording_rule: monitoring/prometheus/rules/aiot-recording-rules.yml
  alert: monitoring/prometheus/alerts/aiot-observability-rules.yml
as_of: 2026-12-23
```

> **口径边界**：本证据只声明「activation 段从无 SSOT 变为有 SSOT（可计算）」，**不声明**其余四段（获客/留存/变现/推荐）已打通；商业闭环整体仍以 `.agents/product-metrics-card.md` 的 verdict 为准（变现段为全链最硬阻断，依赖 T1 计量事实源）。

## 5. 验证命令（可复现）

```bash
# 编译（离线）
mvn -q -pl aiot-device-service -am -DskipTests compile -o
# 单测（须全绿）
mvn -q -pl aiot-device-service -Dtest='TenantActivationServiceTest' test -o
# 证据可检（须同时命中代码 + 配置）
grep -rn 'tenant_activation_rate' aiot-device-service monitoring
```

## 6. 回滚

- 代码面：删除 `TenantActivationService`/`TenantActivationServiceImpl`/`TenantActivationMetrics`/`TenantTotalProvider`/`TenantRepositoryTotalProvider` 与两处接入点调用即可回退；不涉 DDL、不改共享 SSOT。
- 运行面：置 `aiot.growth.activation.enabled=false` 即可关停埋点（业务主链路不受影响）。

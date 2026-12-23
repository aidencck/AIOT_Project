# 商业化计量底座证据集（T1 · commercial-metering）

> 用途：本文件为能力 `commercial-metering`（`.trae/governance/capability-register.json`）的 **evidence 锚点**，
> 按 GAP-01/02/03 逐条列出**可达**技术证据路径。证据均相对仓库根 `/Users/aiden/Projects/AIOT-java`。
> 依据：`docs/adr/0014-commercialization-metering-and-self-service-scope.md`、`docs/tasks/COMMERCIALIZATION_CORE_TASKS.md`（T1）、`.agents/product-metrics-card.md`（GAP-01/02/03）。
> 验收谓词：`bash scripts/check_metering.sh` rc=0。

## 事实源与证据锚点

| GAP | 能力 | 类型 | 证据文件（可达） | 锚点说明 |
|---|---|---|---|---|
| GAP-01 | 租户级用量计量事实源 | DDL | `aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_21__commercial_metering.sql` | 表 `usage_metering`（`uk_usage_metering_tmk (tenant_id, metric_key, meter_period)`） |
| GAP-01 | 用量计量累加/查询 | 代码 | `aiot-device-service/src/main/java/com/aiot/device/service/impl/MeteringServiceImpl.java` | 方法 `recordUsage(...)` / `getUsage(...)`（幂等累加） |
| GAP-02 | 订阅/套餐事实源 | DDL | `aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_21__commercial_metering.sql` | 表 `tenant_plan`（`uk_tenant_plan_tp (tenant_id, plan_code)`） |
| GAP-02 | 套餐实体/仓储 | 代码 | `aiot-device-service/src/main/java/com/aiot/device/entity/TenantPlan.java` · `aiot-device-service/src/main/java/com/aiot/device/mapper/TenantPlanMapper.java` | 订阅事实源实体与持久化边界 |
| GAP-03 | 计费/账单导出 | 代码 | `aiot-device-service/src/main/java/com/aiot/device/service/impl/MeteringServiceImpl.java` | 方法 `exportBilling(tenantId, period)`（最小可用文本导出） |
| GAP-03 | 计费定价与账单结算 | 代码 | `aiot-device-service/src/main/java/com/aiot/device/service/BillingService.java` · `aiot-device-service/src/main/java/com/aiot/device/service/impl/BillingServiceImpl.java` | `computeBill(tenantId, period)`（用量 × 单价 → 明细 + 合计）· `settleBill(tenantId, period)`（幂等结算单据，同一键仅计费一次） |
| GAP-03 | 计价来源（SPI，可剥离/可替换） | 代码 | `aiot-device-service/src/main/java/com/aiot/device/billing/BillingPricingProvider.java` · `aiot-device-service/src/main/java/com/aiot/device/billing/ConfigBillingPricingProvider.java` | 单价来源 = 配置映射 `aiot.billing.unit-price.<metricKey>`；缺价/非法 fail-soft 返回 `null` → 该 metric 计 0 并打日志（不抛未捕获异常） |
| GAP-03 | 账单域视图（与 DTO 解耦） | 代码 | `aiot-device-service/src/main/java/com/aiot/device/billing/BillView.java` | 域视图不泄漏到 controller 契约，为计费能力独立成微服务预留边界 |
| GAP-03 | 计费 REST 端点 | API | `aiot-device-service/src/main/java/com/aiot/device/controller/TenantController.java` | `GET /api/v1/tenants/{tenantId}/billing?period=YYYY-MM`，`@RequireTenantRole(minRole=2)` 强制鉴权 |
| GAP-01/02/03 | 门禁谓词 | 门禁 | `scripts/check_metering.sh` | `predicate=metering_base_ready`，18/18 且 rc=0 通过（含计费三件套 + 计费端点断言 + 元字段自洽） |
| 配额底座 | 超配拦截 | DDL+代码 | `V1_1_21__commercial_metering.sql`（表 `tenant_quota`）· `MeteringServiceImpl.tryConsumeQuota(...)` | 超配返回 false 且不扣减；边界（=上限）通过 |
| 单测（计量底座） | T1 覆盖 | 测试 | `aiot-device-service/src/test/java/com/aiot/device/service/impl/MeteringServiceImplTest.java` | 成功累加 / 越界拦截 / 边界通过 / 账单导出 |
| 单测（计费定价） | T1 覆盖 | 测试 | `aiot-device-service/src/test/java/com/aiot/device/service/impl/BillingServiceImplTest.java` | 定价命中 / 缺价计 0 / 多 metric 合计 / 零用量 / 空周期 / 幂等结算重复只计一次 |

## 三张计量表（迁移 V1_1_21）

- `usage_metering`（GAP-01）：按 `(tenant_id, metric_key, meter_period)` 唯一。
- `tenant_plan`（GAP-02）：按 `(tenant_id, plan_code)` 唯一。
- `tenant_quota`（配额）：按 `(tenant_id, quota_key, period)` 唯一。

## 接口契约（可剥离边界）

`MeteringService`（接口，`com.aiot.device.service`）为计量能力唯一入口，实现类 `MeteringServiceImpl` 不泄漏到 controller；
调用方仅依赖接口，为后续把计量能力独立成微服务预留解耦边界。

- 接口：`aiot-device-service/src/main/java/com/aiot/device/service/MeteringService.java`
- 实现：`aiot-device-service/src/main/java/com/aiot/device/service/impl/MeteringServiceImpl.java`

## 计费定价与账单结算（零 DDL）

计费能力在既有计量底座上**零 DDL** 落地：仅读取既有 `usage_metering` 事实源 + 非敏感配置定价计算，不新增表/迁移。

- **服务边界（可剥离）**：`BillingService`（接口）为计费能力唯一入口，实现类 `BillingServiceImpl` 不泄漏到 controller；
  返回域视图 `BillView`（与 API 响应 DTO `BillingResp` 解耦），为后续把计费能力独立成微服务预留解耦边界。
- **计价读取抽成 SPI**：`BillingPricingProvider`（可替换组件）；默认实现 `ConfigBillingPricingProvider` 从配置映射
  `aiot.billing.unit-price.<metricKey>` 读取单价，未配置/非法一律返回 `null`（fail-soft），由 `BillingServiceImpl` 按
  「该 metric 计 0 + 打日志」处理，**绝不抛未捕获异常**。
- **计价公式**：`amount = quantity × unitPrice`（`BigDecimal` 精确运算）；`totalAmount = Σ amount`。
- **幂等结算**：`ConcurrentHashMap.computeIfAbsent` 以 `(tenantId|period)` 为幂等键——同一键的计价/导出/文本拼装至多执行
  一次（原子），从而「重复调用结果一致且不重复计费」。
- **强制鉴权**：端点 `GET /api/v1/tenants/{tenantId}/billing?period=YYYY-MM` 携带
  `@RequireTenantRole(minRole = 2, denyMessage = "无权限查看该租户账单")`，且 `/api/**` 默认鉴权。
- **非敏感配置**（`aiot-device-service/src/main/resources/application.yml`，密钥不落仓库）：
  - `aiot.billing.currency`（缺省 `CNY`，覆盖变量 `AIOT_BILLING_CURRENCY`）；
  - `aiot.billing.unit-price.<metricKey>`（缺省无价 → 计 0）。

## 回滚

- **DDL 面**：对称回退见迁移文件尾注释：`DROP TABLE tenant_quota / tenant_plan / usage_metering`（三张新增表，不影响存量业务表）。
- **计费面（零 DDL，可逆）**：回退本次新增的 `billing/{BillView,BillingPricingProvider,ConfigBillingPricingProvider}.java`、
  `service/BillingService.java`、`service/impl/BillingServiceImpl.java`、`dto/BillingResp.java`，并移除 `TenantController` 的
  `/billing` 端点映射与构造函数注入即可；计量底座（`MeteringService`）契约不受影响。

## 验证命令（可复现）

```bash
# 编译（离线；失败可去掉 -o 重试一次）
mvn -q -pl aiot-device-service -am -DskipTests compile -o
# 单测（须全绿）
mvn -q -pl aiot-device-service -Dtest='MeteringServiceImplTest,BillingServiceImplTest' test -o
# 门禁（须 rc=0，18/18）
bash scripts/check_metering.sh; echo "RC=$?"
```

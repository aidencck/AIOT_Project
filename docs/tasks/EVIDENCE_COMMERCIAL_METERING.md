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
| GAP-01/02/03 | 门禁谓词 | 门禁 | `scripts/check_metering.sh` | `predicate=metering_base_ready`，rc=0 通过 |
| 配额底座 | 超配拦截 | DDL+代码 | `V1_1_21__commercial_metering.sql`（表 `tenant_quota`）· `MeteringServiceImpl.tryConsumeQuota(...)` | 超配返回 false 且不扣减；边界（=上限）通过 |
| 单测 | T1 覆盖 | 测试 | `aiot-device-service/src/test/java/com/aiot/device/service/impl/MeteringServiceImplTest.java` | 成功累加 / 越界拦截 / 边界通过 / 账单导出 |

## 三张计量表（迁移 V1_1_21）

- `usage_metering`（GAP-01）：按 `(tenant_id, metric_key, meter_period)` 唯一。
- `tenant_plan`（GAP-02）：按 `(tenant_id, plan_code)` 唯一。
- `tenant_quota`（配额）：按 `(tenant_id, quota_key, period)` 唯一。

## 接口契约（可剥离边界）

`MeteringService`（接口，`com.aiot.device.service`）为计量能力唯一入口，实现类 `MeteringServiceImpl` 不泄漏到 controller；
调用方仅依赖接口，为后续把计量能力独立成微服务预留解耦边界。

- 接口：`aiot-device-service/src/main/java/com/aiot/device/service/MeteringService.java`
- 实现：`aiot-device-service/src/main/java/com/aiot/device/service/impl/MeteringServiceImpl.java`

## 回滚

对称回退见迁移文件尾注释：`DROP TABLE tenant_quota / tenant_plan / usage_metering`（三张新增表，不影响存量业务表）。

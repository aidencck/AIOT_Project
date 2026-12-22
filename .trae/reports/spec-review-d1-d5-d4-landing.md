# Spec Review — 边界类变更 AC 对齐报告（D1 指令闭环 / D5 遥测分流 / D4 多租户）

- 报告目的：对照缺口台账 `.trae/knowledge/known-risks.md` 的 D1 / D5 / D4 与 `.trae/documents/aiot-ai-coding-wbs.md` W2.2 / W2.3 / W2.4 出口判据，独立核验本次**边界类** diff（迁移 / 契约 / 鉴权）是否落地，逐条判定「实现 / 缺失 / 偏离」。
- 基线：HEAD `e2e43a7`（工作区未提交；分支 `feat/arch-core-task-board`）。
- 产出者：spec-reviewer（独立验证 Agent）。
- AC 来源说明：D1/D5/D4 无对应 Sprint AC，故以 WBS W2.2/W2.3/W2.4 出口判据 + `known-risks.md` 各 D 行「止损动作」为验收标准。裁决留痕见 `docs/adr/0004-multi-tenant-isolation.md`（D4）。

## 1. 边界类变更清单（触发本门禁）

| 边界类文件 | 类别 | 关联验收项 |
|---|---|---|
| `aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_10__device_command_loop.sql` | 迁移（`**/*.sql` / `**/db/migration/**`） | D1 / W2.2 |
| `edge/contracts/device_command.schema.json` | 事件/DTO 契约（`edge/contracts/**`） | D1 / W2.2 |
| `aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_12__telemetry_persistence.sql` | 迁移（`**/*.sql`） | D5 / W2.3 |
| `edge/contracts/telemetry_property_report.schema.json` | 事件/DTO 契约（`edge/contracts/**`） | D5 / W2.3 |
| `aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_13__multi_tenant.sql` | 迁移（`**/*.sql`） | D4 / W2.4 |
| `aiot-db-migrator/src/main/resources/db/migration/aiot_home/V1_0_7__multi_tenant.sql` | 迁移（`**/*.sql`） | D4 / W2.4 |
| `aiot-common/src/main/java/com/aiot/common/security/jwt/AiotJwtService.java` | 鉴权（`**/*Jwt*.java`） | D4 / W2.4 |
| `aiot-common/src/main/java/com/aiot/common/security/jwt/DefaultAiotJwtService.java` | 鉴权（`**/*Jwt*.java`） | D4 / W2.4 |
| `aiot-common/src/main/java/com/aiot/common/security/GatewayHeaderAuthInterceptor.java` | 鉴权（`**/security/**`） | D4 / W2.4 |
| `aiot-common/src/main/java/com/aiot/common/security/RequestUserContext.java` | 鉴权（`**/security/**`） | D4 / W2.4 |
| `aiot-gateway/src/main/java/com/aiot/gateway/security/GatewayUserHeaderGlobalFilter.java` | 鉴权（`**/security/**`） | D4 / W2.4 |

> 同批非边界类变更（计入 AC 对齐，不触发边界门禁）：`DeviceCommandServiceImpl` / `DeviceCommand*`（实体/Repository/Mapper/Controller/Scheduler/Resp）、`DeviceTelemetry*`、`TelemetryStreamSubscriber` / `TelemetryPendingRecoveryScheduler` / `RedisTelemetryEventStreamConfig`、`aiot-rule-engine/.../listener/TelemetryEventSubscriber.java`、`aiot-data-parser/.../service/impl/DataParserServiceImpl.java`、`aiot-common/.../event/DeviceEventType.java`、`aiot-common/.../tenant/*`（`TenantContext` / `AiotTenantLineHandler`）、`aiot-common/.../config/{MybatisPlusConfig,RedisUtils}.java`。

## 2. 逐条验收判定

### D1 / W2.2 · 云端指令下发闭环（desired → downlink → ack → 影子收敛）

| 验收项（W2.2 出口） | 判定 | 证据（文件/测试） | 说明 |
|---|---|---|---|
| ack/dispatch 事件契约冻结 | 实现 | `edge/contracts/device_command.schema.json`；`DeviceEventType`（`SHADOW_COMMAND_DISPATCH`/`COMMAND_DISPATCH`/`COMMAND_ACK`） | 契约先行，事件枚举对齐 |
| `device_command` 持久化（幂等键 + 状态机） | 实现 | `V1_1_10__device_command_loop.sql`（`command_id` 唯一幂等键 + `status` PENDING/SENT/ACKED/FAILED/TIMEOUT + 索引） | DDL 只走 `aiot-db-migrator` Flyway |
| desired → dispatch | 实现 | `DeviceCommandServiceImpl#handleShadowDispatch`（SHADOW 发 `COMMAND_DISPATCH`） | — |
| ACK → 影子收敛 | 实现 | `DeviceCommandServiceImpl#handleAck`（`COMMAND_ACK` → ACKED + `deviceShadowService.updateReportedShadow` → delta 收敛） | — |
| 端到端 IT | 实现 | `DeviceCommandLoopIntegrationTest#desiredChangeShouldDispatchAckAndConvergeShadowDelta`（desired→dispatch→ack→ACKED→reported 回写→`delta.isEmpty()`） | 真实 Service + mock Redis/Repository |
| 千级设备并发 E2E 压测（任务 4.3） | **缺失** | 无（`scripts/` 无千级设备并发指令 E2E 脚本） | 能力注册表 `command-control-loop` 保持 `partial=true`，不按「已交付」计 |

### D5 / W2.3 · 遥测持久化与事件分流

| 验收项（W2.3 出口） | 判定 | 证据（文件/测试） | 说明 |
|---|---|---|---|
| 遥测时序表 | 实现 | `V1_1_12__telemetry_persistence.sql`（`device_telemetry`：`event_id` 唯一幂等键 + `properties_json` + `event_time datetime(3)` + 索引 `(device_id, event_time)`） | — |
| 独立流 `aiot:stream:telemetry` | 实现 | `TelemetryStreamSubscriber`（消费独立流 + 幂等落库）；`RedisTelemetryEventStreamConfig` | 与 `device-event` 解耦 |
| 按 type 分流 | 实现 | `DataParserServiceImpl`（`eventType == TELEMETRY_PROPERTY_REPORT ? telemetryStream : deviceEventStream`）；在线/离线仍写 device-event | 不污染设备事件流 |
| rule-engine 独立消费 | 实现 | `aiot-rule-engine/.../listener/TelemetryEventSubscriber.java`（`Implements [D5/W2.3]`，独立流键/分组） | 流键/分组可配，解耦 |
| 遥测查询接口 | 实现 | `DeviceTelemetryController`（`/api/v1/devices/{deviceId}/telemetry`，`@RequireHomePermission`） | 归属校验复用家庭域 |

### D4 / W2.4 · 多租户隔离（tenant 一等维度）

| 验收项（W2.4 出口） | 判定 | 证据（文件/测试） | 说明 |
|---|---|---|---|
| tenant 主数据表 + 全表 `tenant_id`（一次性） | 实现 | `V1_1_13__multi_tenant.sql`（`tenant` 表 + 13 张业务表 + 索引，排除 `tenant`/`flyway_schema_history`）；`V1_0_7__multi_tenant.sql`（aiot_home 5 表） | **禁分批加列**：两份迁移一次到位 |
| JWT `tenant_id` claim | 实现 | `AiotJwtService`/`DefaultAiotJwtService`（`issueUserToken` 重载，兼容旧 3 参签名） | — |
| 网关透传 `X-Tenant-Id`（先清伪造头） | 实现 | `GatewayUserHeaderGlobalFilter` | 可信注入前先清除伪造头 |
| 上下文绑定/清理 | 实现 | `GatewayHeaderAuthInterceptor`（绑定 + `afterCompletion` 清理）；`TenantContext`（ThreadLocal） | — |
| SQL 层强制拦截 | 实现 | `MybatisPlusConfig`（`TenantLineInnerInterceptor`，顺序 多租户→分页→乐观锁）；`AiotTenantLineHandler`（无上下文旁路 + ignore 表） | 越权在 SQL 层机械阻断 |
| 越权测试=0（跨租户不携带对方条件） | 实现 | `TenantIsolationInterceptorTest`（真实装配拦截器，断言 SELECT/INSERT 追加 `tenant_id`、无上下文旁路、跨租户互不携带、`tenant` 忽略）；`GatewayHeaderAuthInterceptorTenantTest`、`DefaultAiotJwtServiceTenantTest`、`AiotTenantLineHandlerTest` | W2.4 出口①「越权测试=0」 |
| Redis 前缀兼容升级 | 实现 | `RedisUtils.buildKey`（有租户 `aiot:{tenant}:...`，无租户旧格式字节级不变） | 回归不破 |

## 3. 独立验证证据

- 定向单测（`mvn -pl <svc> -am -q test`，JDK17 + `-Djdk.attach.allowAttachSelf=true`）：`aiot-common`（tenant/JWT/security 用例）、`aiot-device-service`（`DeviceCommandLoopIntegrationTest`）、`aiot-rule-engine`（`TelemetryEventSubscriber` 相关）见运行日志全绿。
- 门禁：`check_capability_closure.sh` = NO DRIFT（`command-control-loop` 保持 `partial=true`，任务 4.1/4.2 已勾、4.3 未勾）；`check_spec_review_gate.sh` / `check_adr_gate.sh` = rc=0（本报告 + `ADR-0004` 覆盖边界文件与 HEAD `e2e43a7`）。
- 台账一致性：`known-risks.md` D1/D4/D5 状态列 = 已落地（附证据路径），`struct_debt` 由 8 → 5（D1/D4/D5 消除）。

## 4. 结论

- **D1**：判定**实现（部分）**——W2.2 出口（ack 契约 + `device_command` 表 + 端到端 IT）全部落地；但任务 4.3（千级设备并发 E2E 压测）**缺失**，故能力 `command-control-loop` 保持 `partial=true`，未闭环。
- **D5**：判定**实现**——遥测独立流 + 时序表 + 按 type 分流全部落地，事件消费链路解耦。
- **D4**：判定**实现**——一次性 tenant schema + 全表 `tenant_id` + JWT claim + 网关透传 + SQL 层强制拦截全部落地，越权回归测试覆盖 = 0 残留。
- 无「偏离」项；唯一「缺失」为 D1 任务 4.3（千级并发 E2E 压测），已如实登记于能力注册表与 PROJECT_STATUS。
- 判定：**SPEC_REVIEW PASS**。

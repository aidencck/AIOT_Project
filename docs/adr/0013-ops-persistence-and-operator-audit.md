# ADR-0013：运维域持久化、操作人审计与软删口径统一

| 项 | 内容 |
|---|---|
| 状态 | 已接受 |
| 日期 | 2026-12-22 |
| 决策人 | 架构（产品逻辑完整性验收 → P0/P1/P2 修复批次） |
| 关联风险 | 见 `.trae/knowledge/known-risks.md`（运维数据丢失 / 审计不可追溯 / 软删口径二义） |
| 关联需求/PR | 产品验收 `docs/product/AIOT_PRODUCT_LOGIC_ACCEPTANCE_AND_REMEDIATION.md` Issue BO-P0-1 / BO-P0-2 / BO-P1-1 / BO-P1-2 / BO-P2-1；基线 HEAD `aa19818`（工作区未提交） |
| 取代/被取代 | 修订 `ADR-0004`（多租户隔离）在运维域的适用；无替代链 |

## 背景与问题

产品逻辑完整性验收识别 5 个缺口，其中 2 个 P0 阻断量产：

- **BO-P0-1 运维域内存态**：告警/工单/审计仅存 Redis Hash（`aiot:ops:alarms|work-orders|audits`），重启或内存驱逐即丢失；且**无 `tenant_id`**，违反 `ADR-0004` 多租户隔离；无法按租户审计。证据：`aiot-rule-engine/.../repository/OpsRecordRepository.java`。
- **BO-P0-2 操作人审计缺失**：全库 0 张表有 `create_by/update_by`（仅 AI 两表有 `operator_id`）；`MyMetaObjectHandler` 仅填充时间戳与 `isDeleted`。无法回答「谁改了这台设备 / 这条规则 / 这个成员」。
- **BO-P1-1 AI 5 表无逻辑删除**：`ai_*` 表删除即物理丢失，软删语义与业务表不一致。
- **BO-P1-2 软删口径二义**：`.cursorrules` 规定「手写 `is_deleted=0`，禁 `@TableLogic`」，但 auth/home/device 三服务 `application.yml` 仍配 `logic-delete-field: isDeleted`（口径并存）。
- **BO-P2-1 枚举无 DB 级约束**：`role`/`status` 等仅注释约定，DB 可写非法值。

## 决策

| 决策 | 对象 | 方案 | 依据 |
|---|---|---|---|
| D1 | 运维域（告警/工单/审计） | 新增 `ops_alarm` / `ops_work_order` / `ops_audit`（`aiot_cloud` 库），含 `tenant_id` + `is_deleted`；`OpsRecordRepository` 改为 MySQL 持久化（SSOT），Redis 降级为镜像/回退 | 审计可追溯 + 多租户隔离；Redis 仅作缓存不作为 SSOT |
| D2 | 业务写表操作人审计 | 加 `create_by`/`update_by varchar(64)`；扩展 `MyMetaObjectHandler` 从 `RequestUserContext` 填充（无上下文**保持 NULL**，不写 `system` 等占位值，避免污染审计） | 等保/审计红线；IMPL 有 `RequestUserContext` 现成上下文 |
| D3 | AI 5 表软删 | 补 `is_deleted tinyint NOT NULL DEFAULT 0`，统一软删语义 | 用户裁决：统一软删 |
| D4 | 软删口径 | **对齐红线**：删除 auth/home/device 三服务 `logic-delete-field/value` 配置，统一「手写 `is_deleted=0`」 | 单一口径，防漂移（信息论 I1） |
| D5 | 枚举约束 | 对域内确定的 `role`/`status` 加 DB `CHECK` | MySQL 8 支持；入库层拦截脏数据 |

**租户口径说明**：运维记录由规则消费链路写入，消费端无租户上下文 → 按 `ADR-0004`「无租户上下文旁路」，`tenant_id` 默认 `'platform'`；后续如引入设备→租户映射，可回填。

## 备选方案

| 方案 | 说明 | 成本 | 风险 | 结论 |
|---|---|---|---|---|
| A 运维域落 MySQL + 补审计列（本决策） | 一次性收敛 | 中 | 低 | **采纳** |
| B 运维域仅加 Redis 持久化（AOF/RDB） | 复用现有 | 低 | **高**：无法按租户隔离、无 SQL 审计、驱逐仍丢 | 否决 |
| C 审计用独立审计库/表 | 解耦 | 高 | 中：增加跨库 join，超出当前收益 | 否决 |
| D 保留 `@TableLogic` 自动软删 | 少写代码 | 低 | 高：与红线冲突，多口径并存即熵 | 否决 |

## 影响面

| 维度 | 影响 | 需同步项 |
|---|---|---|
| 表结构 | 新增 3 表；9 张 cloud 表 + 5 张 home 表加审计列；5 张 AI 表加软删；3 处 CHECK | `aiot-db-migrator`：`aiot_cloud/V1_1_17..20`、`aiot_home/V1_0_9..10` |
| 服务职责 | `aiot-rule-engine` 运维域由 Redis 改 MySQL（同库，不新增跨服务调用） | `.trae/knowledge/architecture-map.md` |
| 路由/接口 | 无变化（`OpsAdminController` 契约不变） | — |
| 事件/DTO | 无变化（`AlarmRecord`/`WorkOrderRecord`/`AuditRecord` 字段不变） | — |
| 实体 | 新增 ops 三实体；业务实体补审计/软删字段 | `aiot-common` `MyMetaObjectHandler`；各服务 entity |
| 配置 | 删 3 服务 `logic-delete-field/value` | `aiot-{auth,home,device}-service/.../application.yml` |
| 前端 | 无变化 | — |

## 落地子任务拆分

1. WS-1 迁移 `V1_1_17` + `OpsRecordRepository` 改造 + 单测。
2. WS-2 迁移 `V1_1_18`/`V1_0_9` + `MyMetaObjectHandler` 扩展 + 单测。
3. WS-5 迁移 `V1_1_19` + AI 实体软删 + 查询过滤。
4. WS-4 删 3 服务 yml 配置。
5. WS-6 迁移 `V1_1_20`/`V1_0_10` + CHECK。
6. 契约回填：迁移头引用本 ADR；门禁双跑 `check_adr_gate.sh` / `check_spec_review_gate.sh` rc=0。

## 回滚策略

- 迁移回滚对称：DROP 新增列/表/约束。
- D4 配置回滚：恢复 yml 三行。
- 风险边界：均为「加列 / 加表 / 加约束」，`is_deleted`/审计列允许 NULL 或默认值，历史行兼容，可安全前推 / 回退。
- 取代链：本 ADR 修订 `ADR-0004` 在运维域的适用边界，不改写其租户模型主体。

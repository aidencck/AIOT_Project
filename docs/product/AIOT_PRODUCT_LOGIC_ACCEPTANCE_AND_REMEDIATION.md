---
status: review-pending
owner: 产品总监
audience: 技术总监 → 专项子 Agent
fact_source: .trae/governance/capability-register.json + 代码实测 + docs/adr/*
baseline_head: aa19818
updated_at: 2026-12-22
---

# AIOT Cloud 产品逻辑完整性与链路闭环 —— 验收结论与修改建议（V1.0）

> 视角：产品总监（产品逻辑 / 系统性 / 逐链路闭环）。
> 交付：技术总监据此调用专项子 Agent 逐条落地修复，每条问题 = 一条可验收门禁。
> 判据原则：**无机械证据不入验收**（对齐 `.trae/checklists/GATE_FIRST.md`）。

---

## 0. 一页结论（定方向）

| 维度 | 现状 | 达标线（完整业务系统） | 判定 |
|---|---|---|---|
| 主链路闭环 | 8 条：5 闭环 / 1 冻结 / **1 断链** / 1 状态漂移 | 量产面链路 100% 闭环且有证据 | **未达标** |
| 对象覆盖 | 20 表 / 8 域 | 域内无内存态对象 | **未达标**（运维域内存态） |
| 属性完整性 | 审计操作人 **0/20** 表 | 写操作可追溯「谁改的」 | **未达标** |
| 规则约束 | 唯一键/软删/幂等/乐观锁已落；**无 DB 级 CHECK** | 关键枚举 DB 可拒绝非法值 | **部分达标** |
| 关联完整性 | 物理 FK 2 条 + 逻辑关联约 26 条 | 关键聚合根有引用完整性 | 部分达标（有意弱约束） |

**卡口（阻断量产）2 个 P0**：
1. **BO-P0-1** 运维域（告警/工单/审计）仅存 Redis → 重启即审计链断裂、无租户隔离。
2. **BO-P0-2** 全库无操作人审计列（`create_by`/`update_by`）→ 无法回答「谁改了这台设备/这条规则」。

**修复后可达标**：P0×2 + P1×3 + P2×1，共 6 条工作流（§5）。

---

## 1. 链路闭环矩阵（产品逻辑完整性）

| # | 链路 | 端到端路径 | 闭环状态 | 关键证据（事实源） |
|---|---|---|---|---|
| L1 | 设备接入与鉴权 | EMQX HTTP Auth → Webhook → Redis Stream → 在线状态 | ✅ 闭环 | `capability-register: device-access-auth closed=true` |
| L2 | 设备/产品全生命周期 | 产品/设备 CRUD → 配网 → 影子读写 | ✅ 闭环 | `capability-register: device-lifecycle closed=true` |
| L3 | 云端指令下发 | desired → downlink → ack → 影子收敛 | ⚠️ **状态漂移** | 代码已改全局键（`DeviceShadowServiceImpl.buildGlobalKey`），注册表仍 `closed=false` |
| L4 | 遥测解析与规则触发 | MQTT → 解析 → 规则 → 告警 | ⏸ 冻结 planned | `capability-register: telemetry-rule-pipeline planned=true`；`docs/adr/0007` |
| L5 | 规则命中→告警通知到人 | 规则 → 通知中心 → 企业微信 | ✅ 闭环 | `NotificationDispatchService` + 测试 |
| L6 | 用户/家庭/房间 RBAC | 注册登录 → 家庭/房间 → 角色鉴权 | ✅ 闭环 | `capability-register: user-home-rbac closed=true` |
| L7 | 多租户隔离 | tenant 表 → 全表 tenant_id → JWT → SQL 强制 | ✅ 闭环 | `V1_1_13` + `docs/adr/0004` |
| L8 | 运维闭环（告警/工单/审计） | 规则命中 → 告警 → 派单 → 审计留痕 | ❌ **断链** | `OpsRecordRepository`（Redis Hash，无 MySQL/tenant_id/is_deleted） |

**核心判断**：量产面（L1/L2/L3/L5/L6/L7）中 **L3 状态未关闭**、**L8 断链**；L4 已由 ADR-0007 显式冻结，不计入交付门禁。

---

## 2. 系统性评估（对象 / 属性 / 关联 / 规则 四维）

### 2.1 业务对象覆盖（8 域 / 20 表）

| 域 | 对象（表） | 持久化 | 租户隔离 | 逻辑删除 |
|---|---|---|---|---|
| 用户 | user_info | MySQL | 全局账号（有意） | ✅ |
| 家庭 | home_info / room_info / home_member / home_delete_compensation_task | MySQL | ✅ | ✅ |
| 设备 | product_info / device_info / device_credential / firmware_package | MySQL | ✅ | ✅ |
| OTA | ota_upgrade_task / ota_upgrade_record | MySQL | ✅ | ✅ |
| 指令 | device_command | MySQL | ✅ | ✅ |
| 遥测 | device_telemetry | MySQL | ✅ | ✅ |
| AI | ai_diagnosis_record / ai_feedback_record / ai_case_library / ai_mysql_write_outbox / ai_case_materialization_task | MySQL | ✅ | ❌ **无** |
| 租户 | tenant / tenant_member | MySQL | 平台级（有意旁路） | ✅ |
| **运维** | **alarm / work_order / audit** | **Redis（内存态）** | **❌** | **❌** |

### 2.2 属性完整性

- 主键：20/20 ✅；租户列：19/20（运维域缺）。
- **操作人审计（create_by/update_by）：0/20 ❌**——`MyMetaObjectHandler` 仅填充 `createTime/updateTime/isDeleted`，无操作人。
- 乐观锁 `@Version`：4 表（Device/OtaUpgradeTask/Home/Room），其余写表无并发保护。
- 逻辑删除：15/20（AI 5 表缺）。

### 2.3 关联完整性

- 物理 FK：仅 AI 闭环 2 条（`V1_1_1`：feedback→diagnosis、case→feedback）；其余靠应用层逻辑关联（约 26 条），有意弱约束、换取可剥离。
- 结论：**关联完整性达标但需明示**——建议在 `known-risks.md` 记录「弱 FK = 有意边界决策」，避免被误判为缺陷。

### 2.4 规则 / 约束完整性

| 约束类型 | 落地 | 证据 |
|---|---|---|
| 租户唯一键 + 软删复用 | ✅ | `V1_1_14` + `ADR-0009` |
| 写幂等（40902 / Redis TTL 1800s） | ✅ | `IdempotencyKeyFilter` + `ADR-0006` |
| Outbox + 死信（MAX_RETRY=5） | ✅ | AI 闭环表 |
| 乐观锁 | ✅ 4 表 | `MybatisPlusConfig` |
| **DB 级枚举/业务 CHECK** | ❌ 仅注释+应用层 | status/role/scene_type 可被直写非法值 |

---

## 3. 问题登记册（Issue Register · 拿来即用）

> 每条：现象 → 证据 → 业务影响 → 修复 AC → 守护门禁 → 责任子 Agent。

### P0（阻断量产）

#### BO-P0-1 运维域无持久化（内存态对象）
- **现象**：告警/工单/审计仅写 Redis Hash，重启或内存驱逐即数据丢失。
- **证据**：`aiot-rule-engine/.../repository/OpsRecordRepository.java:21-23`（`aiot:ops:alarms|work-orders|audits`，`RedisTemplate.opsForHash`）。
- **业务影响**：审计链断裂 → 不满足审计可追溯；无 `tenant_id` → 违反 `ADR-0004` 多租户隔离；无法按租户查询运维数据。
- **修复 AC**：新增 `aiot_cloud` 迁移建 `ops_alarm`/`ops_work_order`/`ops_audit` 表（含 `tenant_id` + `is_deleted` + 唯一键含软删）；`OpsRecordRepository` 改 MyBatis-Plus；对 `OpsClosureService` 全链路补单测。
- **守护门禁**：`check_code_doc_drift.sh`（表↔文档）+ 新增运维域契约测试。
- **边界类**：是（`**/db/migration/**`）→ 需 ADR + spec-review。

#### BO-P0-2 操作人审计缺失
- **现象**：无法追溯「谁创建/修改了设备、规则、家庭成员」。
- **证据**：全仓迁移无 `create_by/update_by` 列（仅 AI 两表 `operator_id`）；`MyMetaObjectHandler.java:16-26` 仅填时间戳。
- **业务影响**：不满足等保/审计红线；事故定责不可行。
- **修复 AC**：业务写表迁移加 `create_by`/`update_by varchar(64)`；扩展 `MyMetaObjectHandler` 从 `RequestUserContext` 填充；关键写接口断言操作人落库。
- **守护门禁**：新增审计列覆盖率断言（`create_by` 覆盖业务写表 = 100%）。
- **边界类**：是 → 需 ADR + spec-review。

### P1（产品化阻塞）

#### BO-P1-1 AI 5 表无逻辑删除
- **现象**：`ai_*` 表删除即物理丢失，无法留痕/回滚。
- **证据**：`V1_1_0__ai_minimal_loop.sql` / `V1_1_2__ai_mysql_outbox_tables.sql` 无 `is_deleted`。
- **业务影响**：软删语义不统一；审计与恢复能力缺失。
- **修复 AC**：产品判定后，统一补 `is_deleted`（或明示「AI 记录不可删」并在 `known-risks.md` 登记）。
- **守护门禁**：软删语义一致性断言。

#### BO-P1-2 逻辑删除口径并存（二义）
- **现象**：`.cursorrules` 规定「软删手写 `is_deleted=0`，**禁 @TableLogic**」；但 auth/home/device 三服务 `application.yml` 仍配 `logic-delete-field: isDeleted`。
- **证据**：`aiot-auth-service/src/main/resources/application.yml:35`、`aiot-home-service/.../application.yml:31`、`aiot-device-service/.../application.yml:73`。
- **业务影响**：口径二义，存在误用/漂移风险（改一处不知另一处）。
- **修复 AC**：删除三处 `logic-delete-field/value` 配置，对齐 `.cursorrules` 手写口径；或反向修订红线并留 ADR。二选一，不允许并存。
- **守护门禁**：`check_vibe_gates.sh` 扩展断言「无 `logic-delete-field` 与红线并存」。

#### BO-P1-3 指令闭环状态漂移
- **现象**：`command-control-loop` 注册表 `closed=false`，但代码已改全局键（跨租户前缀分裂问题已修）。
- **证据**：`DeviceShadowServiceImpl.java:158-160`（`buildGlobalKey`，读写同键）；`capability-register` 仍 `closed=false`。
- **业务影响**：能力闭环门禁长期红；对外能力状态失真。
- **修复 AC**：实跑 `scripts/test_command_loop_concurrency.sh` 产出 `status=passed` 报告，回填注册表 `closed=true` + 证据。
- **守护门禁**：`check_capability_closure.sh`。

### P2（改进）

#### BO-P2-1 关键枚举无 DB 级 CHECK
- **现象**：`status`/`role`/`scene_type`/`node_type` 仅注释约定，DB 可写非法值。
- **证据**：`V1_0_0__baseline.sql` 全表无 `CHECK`。
- **业务影响**：脏数据无法在入库层拦截。
- **修复 AC**：为高价值枚举列加 `CHECK`（或应用层统一枚举校验 + 单测）。MySQL 8 支持 `CHECK`。
- **守护门禁**：枚举校验单测 + schema 契约。

---

## 4. 验收标准与硬门禁（卡结果）

| 门禁 | 命令 | 通过判据 |
|---|---|---|
| G-A 构建 | `./aiotctl build all` | `mvn` 0 失败 |
| G-B 单测 | `mvn test`（受影响模块） | 0 失败 0 错误 |
| G-C 迁移 | `./aiotctl migrate --db all` | Flyway `validate` 0 失败 |
| G-D 能力闭环 | `bash scripts/check_capability_closure.sh` | `capability_closure_rate` 提升，`command-control-loop` closed |
| G-E 边界留痕 | `bash scripts/check_adr_gate.sh && bash scripts/check_spec_review_gate.sh` | rc=0 |
| G-F 治理 | `bash scripts/check_vibe_gates.sh` | rc=0 |
| G-G 指令闭环 | `bash scripts/test_command_loop_concurrency.sh` | 报告 `status=passed`、`shadow_converged_rate=1.0` |

**DoD**：G-A..G-G 全绿 + 每条 Issue 的 AC 勾选完成 + `capability-register` / `PROJECT_STATUS` / `capability-matrix` 三处同步（`check_capability_closure.sh` 判漂移）。

---

## 5. 落地编排（技术总监 → 子 Agent 分工）

> 隔离红线（`AGENTS.md §7`）：**并行任务必须独立 `git worktree`**，禁止共享工作区。
> 边界类（DDL）必须留 ADR + spec-review（`check_adr_gate.sh` / `check_spec_review_gate.sh`）。

| WS | 对应 Issue | 产出 | 依赖 | 建议执行体 | 隔离 |
|---|---|---|---|---|---|
| WS-1 | BO-P0-1 | `ops_alarm/work_order/audit` 迁移 + Repository 改造 + 单测 | ADR-0013 | backend-architect + general_purpose_task | worktree-1 |
| WS-2 | BO-P0-2 | 审计列迁移 + `MyMetaObjectHandler` 扩展 + 断言 | ADR-0013 | backend-architect + general_purpose_task | worktree-2 |
| WS-3 | BO-P1-3 | 指令闭环压测复测 + 注册表回填 | 代码已就绪 | general_purpose_task | 无需 |
| WS-4 | BO-P1-2 | 三服务 yml 口径统一 + 门禁断言 | — | general_purpose_task | 无需 |
| WS-5 | BO-P1-1 | AI 表软删语义裁决 + 落地 | — | product-agent 裁决 → general_purpose_task | 无需 |
| WS-6 | BO-P2-1 | 枚举 CHECK / 应用层校验 + 单测 | — | general_purpose_task | 无需 |
| WS-7 | 全量 | ADR-0013 + spec-review 报告 + 门禁全绿 | WS-1..6 | spec-reviewer + vibe-ops-master | 主工作区 |

**执行顺序**：WS-1/WS-2 并行（各 worktree）→ WS-3/4/5/6 串行（低风险、无冲突）→ WS-7 收口。

**边界类治理留痕**：新增 `docs/adr/0013-ops-persistence-and-operator-audit.md` + `.trae/reports/spec-review-<sha>.md`。

---

## 附：证据索引

| 文件 | 用途 |
|---|---|
| `.trae/governance/capability-register.json` | 能力闭环 SSOT |
| `aiot-rule-engine/.../repository/OpsRecordRepository.java` | 运维域内存态证据 |
| `aiot-common/.../config/MyMetaObjectHandler.java` | 审计填充缺失证据 |
| `aiot-db-migrator/.../aiot_cloud/V1_1_0__ai_minimal_loop.sql` | AI 表无软删证据 |
| `aiot-auth-service|home-service|device-service/.../application.yml` | 软删口径并存证据 |
| `aiot-device-service/.../impl/DeviceShadowServiceImpl.java` | 指令闭环全局键证据 |
| `docs/adr/0004-multi-tenant-isolation.md` / `0007-data-plane-freeze.md` / `0009-*.md` | 决策基线 |

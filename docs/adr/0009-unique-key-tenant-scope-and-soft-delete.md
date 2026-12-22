# ADR-0009：唯一键租户口径与软删复用（含 OTA 任务乐观锁）

| 项 | 内容 |
|---|---|
| 状态 | 已接受 |
| 日期 | 2026-12-22 |
| 决策人 | 架构（业务对象完整性梳理 → 批次A 数据键修复） |
| 关联风险 | 见 `.trae/knowledge/known-risks.md`（数据域：唯一键隔离维度错配 / 软删占用） |
| 关联需求/PR | 业务对象梳理结论 BO-1 / BO-2 / BO-9；基线 HEAD `aa19818`（工作区未提交） |
| 取代/被取代 | 修订 `docs/adr/0004-multi-tenant-isolation.md` 的「唯一键全局口径」隐含前提；无替代链 |

## 背景与问题

- `aiot_cloud` 由 `V1_1_13__multi_tenant.sql` 为 13 张表补齐 `tenant_id`（`aiot_home` 由 `V1_0_7__multi_tenant.sql` 为 5 张表补齐），但**唯一键仍停留在「全局」口径**，导致隔离维度与约束维度错配：
  - **误拦复用**：`product_info.uk_product_key(product_key)`、`device_info.uk_product_device_name_deleted(product_key, device_name, is_deleted)`、`firmware_package.uk_product_version(product_key, version)` 均为跨租户全局唯一 → 租户 A 已占用的 `product_key` / 设备名 / 固件版本，租户 B **无法复用**（被全局唯一键误拦）。
  - **软删占用**：`device_info.uk_device_sn(device_sn)` 未含 `is_deleted`，软删后同一 SN 无法复用，且与其 `device_name` 唯一键（已含 `is_deleted`）口径不一致；`user_info.uk_phone(phone)`、`home_member.uk_home_user(home_id, user_id)` 同理——账号注销 / 成员退出后同一手机号 / 同一 home+user 无法重新建立。
- 不决策的代价：多租户 SaaS 场景下「第二租户无法建同名产品 / 设备名 / 固件版本」，且软删记录永久占用唯一键，属产品可用性的硬阻断。
- 关联一致性缺口：`ota_upgrade_task` 并发上报 success/failed 与并发取消存在「后写覆盖先写」（读-改-写），无乐观锁版本号。

## 决策

对 6 处唯一键按「语义归属」重定口径（**均为放宽**：新键为旧键超集，既有数据 `tenant_id` 默认 `'platform'`，不会触发重复键，**无需数据清理**），并补齐 OTA 任务乐观锁。

| 决策 | 对象 | 旧键 | 新键 | 口径依据 |
|---|---|---|---|---|
| D1 | `aiot_home.user_info` | `uk_phone(phone)` | `uk_user_info_phone_deleted(phone, is_deleted)` | **保持全局账号语义**（一个手机号 = 一个账号，跨租户唯一）；仅补软删复用，账号注销后同手机号可重注册 |
| D2 | `aiot_cloud.product_info` | `uk_product_key(product_key)` | `uk_product_info_tenant_key(tenant_id, product_key)` | 产品目录**租户内唯一** |
| D2 | `aiot_cloud.device_info`（名） | `uk_product_device_name_deleted(product_key, device_name, is_deleted)` | `uk_device_info_tenant_prod_name(tenant_id, product_key, device_name, is_deleted)` | 设备名**租户内**唯一 + 软删复用 |
| D2 | `aiot_cloud.firmware_package` | `uk_product_version(product_key, version)` | `uk_firmware_pkg_tenant_prod_ver(tenant_id, product_key, version)` | 固件版本**租户内唯一** |
| D3 | `aiot_cloud.device_info`（SN） | `uk_device_sn(device_sn)` | `uk_device_info_sn_deleted(device_sn, is_deleted)` | **厂商全局序列号**（制造期分配、物理唯一，**不加 tenant_id**）；仅补软删复用，与其 name 键口径对齐 |
| D4 | 平台级身份键 | `uk_global_device_id` / `uk_auth_identity` / `uk_package_id` | **保持不变** | 平台级主数据身份，跨租户全局唯一，无软删复用诉求 |
| D5 | `aiot_cloud.ota_upgrade_task` | 无 | `ADD COLUMN version int NOT NULL DEFAULT 0` | 乐观锁（`@Version` + `OptimisticLockerInnerInterceptor`），防并发上报 / 取消丢更新 |

## 备选方案

| 方案 | 说明 | 成本 | 风险 | 结论 |
|---|---|---|---|---|
| A 语义归属法（本决策） | 按对象语义区分「租户内唯一」与「全局唯一」，软删一律纳入唯一键 | 低（DROP+ADD 同迁移原子完成；无需数据清理） | 低 | **采纳** |
| B 全表统一加 `tenant_id` 前缀 | 所有唯一键无差别前置 `tenant_id` | 中 | **错**：`device_sn` 为物理序列号、`phone` 为账号，加租户维度将破坏物理 / 账号唯一性，制造脏数据 | 否决 |
| C 唯一键全部改普通索引 + 应用层去重 | 放弃 DB 级约束 | 中 | 高：并发下应用层去重无强一致保证，退化为「最终一致」甚至重复 | 否决 |
| D 软删改为物理删除 | 彻底规避软删占用 | 中 | 高：破坏审计与恢复能力，与全链路可观察性目标冲突 | 否决 |

## 影响面

| 维度 | 影响 | 需同步项 |
|---|---|---|
| 表结构 | 6 处唯一键重定 + `ota_upgrade_task.version`；全部为放宽 / 加列，无数据清理 | `aiot-db-migrator` Flyway：`aiot_cloud/V1_1_14__unique_key_tenant_scope_and_soft_delete.sql`、`aiot_cloud/V1_1_15__ota_task_optimistic_lock.sql`、`aiot_home/V1_0_8__soft_delete_unique_keys.sql` |
| 服务职责 | 无变化（不新增跨服务调用） | `.trae/knowledge/architecture-map.md` §1（职责不变，无需改） |
| 路由/接口 | 无变化 | — |
| 事件/DTO | 无变化 | — |
| 实体 | `OtaUpgradeTask` 增 `@Version version` | `aiot-device-service/.../entity/OtaUpgradeTask.java`（已同步） |
| 前端 | 无变化 | — |

## 落地子任务拆分

1. 迁移落地：`V1_1_14`（cloud，4 键）+ `V1_0_8`（home，2 键）。验收：`./aiotctl migrate --db all` → Flyway `validate` 0 失败、`migrate` 0 失败。
2. OTA 乐观锁：`V1_1_15` + `OtaUpgradeTask.version`。验收：`OtaServiceImplTest` / `OtaUpgradeTask` 并发用例全绿（版本不匹配即 `update rows=0` 触发重试或拒绝）。
3. 契约回填：迁移文件头引用本 ADR；门禁双跑 `check_adr_gate.sh` / `check_spec_review_gate.sh` rc=0。

## 回滚策略

- **迁移回滚**：DROP 新键 + ADD 回旧键（与迁移 `DROP+ADD` 对称）；D5 回滚为 `ALTER TABLE ota_upgrade_task DROP COLUMN version`。
- **风险边界**：因均为「放宽」（新键为旧键超集）+ 加列（`DEFAULT 0`），回滚**不会产生重复键冲突**，可安全前推 / 回退。
- **取代链**：本 ADR 不改写 `ADR-0004`，仅修订其「唯一键全局口径」的隐含前提；若后续多租户模型演进（如全局账号改为租户内账号），以新 ADR 取代本文 D1。

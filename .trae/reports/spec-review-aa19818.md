# Spec Review — 业务对象完整性整改 AC 对齐报告（批次A/B/C）

- 基线：HEAD `aa19818`（工作区未提交）
- 产出者：spec-reviewer（独立验证 Agent）
- AC 来源说明：本轮为「业务对象梳理」整改，无独立 Sprint AC 文件；验收标准 = 业务对象梳理结论（缺陷编号 BO-1~BO-17）中本轮授权落地的子集（BO-1/BO-2/BO-3/BO-4/BO-5/BO-8/BO-9/BO-10）。裁决留痕见 `docs/adr/0009-unique-key-tenant-scope-and-soft-delete.md`（批次A）与 `docs/adr/0005-platform-role-access-control.md`、`docs/adr/0004-multi-tenant-isolation.md`、`docs/adr/0002-device-secret-at-rest-protection.md`（批次B）。
- 独立性声明：仅依据「AC 判据 + 当前工作区代码事实 + 基线/前置迁移对照」判定；不采信实现者口述或 commit message。基线 sha 经 `.git/refs/heads/feat/arch-core-task-board` 独立复核 = `aa19818d74a3de951069ff692acc237698f5e27e`。
- 核验边界（诚实声明）：本 Agent 为只读、无执行（exec）工具，**无法实跑 `git diff <base>..<head>`**；故对「变更增量」以「当前工作区终态 + 基线/前置迁移原文比对」核验，对涉及「移除既有签名」的项（仅第 7 项）已标注该限制，见 §3.3 观察项 O6。

## 1. 边界类变更清单（触发本门禁）

| 文件 | 类别 | 关联缺陷编号 |
|---|---|---|
| `aiot-db-migrator/.../aiot_cloud/V1_1_14__unique_key_tenant_scope_and_soft_delete.sql` | 数据键 / 迁移（`**/db/migration/**`、`*.sql`） | BO-1 / BO-2 |
| `aiot-db-migrator/.../aiot_cloud/V1_1_15__ota_task_optimistic_lock.sql` | 数据键 / 迁移 | BO-9 |
| `aiot-db-migrator/.../aiot_home/V1_0_8__soft_delete_unique_keys.sql` | 数据键 / 迁移 | BO-2 |
| `aiot-common/.../common/tenant/AiotTenantLineHandler.java` | 安全加固 / 租户隔离（`.../tenant/`） | BO-3 |
| `aiot-common/.../common/security/DeviceSecretCodec.java` | 安全（`**/security/**`） | BO-8 |
| `aiot-common/.../common/security/RequirePlatformRole.java` | 安全 / 鉴权（`**/security/**`） | BO-5 |
| `aiot-common/.../common/security/RequirePlatformRoleAspect.java` | 安全 / 鉴权（`**/security/**`） | BO-5 |
| `aiot-common/.../common/security/PlatformRoleService.java` | 安全 / 鉴权（`**/security/**`） | BO-5 |
| `aiot-rule-engine/.../rule/controller/OpsAdminController.java` | 安全 / 鉴权端点（controller 写端点） | BO-5 |
| `aiot-device-service/.../device/security/HomePermissionService.java` | 安全 / 跨服务租户透传（`**/security/**`） | BO-10 |
| `aiot-rule-engine/.../rule/repository/AiMysqlRecordWriter.java` | 一致性 / 边界（裸 JDBC 租户写入） | BO-4 |
| `aiot-device-service/.../device/entity/OtaUpgradeTask.java` | 一致性 / 实体映射 | BO-9 |

## 2. 逐条判定表

| # | 验收项 | 判定 | 证据（文件#行号/关键词） | 说明 |
|---|---|---|---|---|
| 1 | `product_info`/`device_info`/`firmware_package` 唯一键上收 `tenant_id`；`device_info.uk_device_sn`→`(device_sn, is_deleted)`（不加 tenant_id）；DROP+ADD 同迁移原子；平台级三键不变 | 实现 | `V1_1_14__...sql:28-42`（`uk_product_info_tenant_key`/`uk_device_info_tenant_prod_name`/`uk_firmware_pkg_tenant_prod_ver`/`uk_device_info_sn_deleted` 四组 DROP+ADD），`:30/:34/:38/:42` 键定义，`:21-22` 声明三键不变 | 4 组 ALTER 均「DROP 旧键 + ADD 新键」同语句原子完成；SN 键未含 tenant_id，符合「厂商全局序列号」语义 |
| 2 | `ota_upgrade_task` 加 `version int NOT NULL DEFAULT 0` | 实现 | `V1_1_15__...sql:4-5`（`ADD COLUMN version int NOT NULL DEFAULT 0 ... AFTER update_time`） | 列名/类型/默认值均符合；`AFTER update_time` 列存在（`V1_0_0__baseline.sql:83`） |
| 3 | `user_info.uk_phone`→`(phone, is_deleted)`（不加 tenant_id）；`home_member.uk_home_user`→`(home_id, user_id, is_deleted)` | 实现 | `V1_0_8__...sql:20-26`（`uk_user_info_phone_deleted`、`uk_home_member_home_user_deleted`） | phone 键保持全局账号语义（无 tenant_id）；旧键名/列名与基线逐字一致（见 §3.1） |
| 4 | `AiotTenantLineHandler.ignoreTable`：已鉴权请求无租户上下文 → fail-closed 抛异常；无身份 → 旁路 | 实现 | `AiotTenantLineHandler.java:64-74`（`tenant` 为空且 `RequestUserContext.get()!=null` → 抛 `IllegalStateException`；否则 `return true`） | 与 ADR-0004 §5「无租户上下文时旁路（后台/系统路径）」兼容：后台线程（无身份）保持旁路，已鉴权请求改为 fail-closed |
| 5 | `DeviceSecretCodec` 新增 `secretRequired`（默认 true），空密钥+required → fail-fast；保留单参构造器（=required=false） | 实现 | `DeviceSecretCodec.java:56-67`（`@Value("${...device-secret-required:true}")`；空且 required→`IllegalStateException`），`:81-83`（单参构造 `this(keyMaterial, false)`） | 默认值 true 到位；单参构造仅测试使用（§3.3 O5）。静默降级结论：**生产非风险**（staging/prod 默认 true，`application-common.yml:130` 仅 `dev,test` profile 显式置 false，`:126-130` 注释声明） |
| 6 | 平台角色身份源改 `RequestUserContext`；fail-closed（白名单空即拒绝） | 实现 | `RequirePlatformRoleAspect.java:34-40`（身份取自 `RequestUserContext.get()`；无身份→`UNAUTHORIZED`，非管理员→`FORBIDDEN`）；`PlatformRoleService.java:26-43`（白名单空 → `Set.of()`，`isPlatformAdmin` 恒 false） | 已自 device-service 下沉至 aiot-common；`aiot-device-service/**/security/` 已无 RoleService 副本（仅 `HomePermissionService`），无重复定义。文档漂移见 §3.3 O3 |
| 7 | `OpsAdminController` 6 个写端点加 `@RequirePlatformRole`；operator/assignee 改由 `RequestUserContext` 取，为空抛 UNAUTHORIZED | 实现 | `OpsAdminController.java:88/98/122/132/144/204`（6 处 `@RequirePlatformRole`）；`:214-220` `currentOperator()`（无身份→`UNAUTHORIZED`）；`:137` resolve 用 `currentOperator()` | 6 写端点 = ack/resolve 告警、claim/resolve 工单、SLA check、control-plane drain。写端点已无 `@RequestParam operator/assignee`；残留体字段见 §3.3 O1/O2 |
| 8 | `HomePermissionService` 两处 WebClient 补 `X-Tenant-Id` | 实现 | `HomePermissionService.java:59`、`:96`（`.defaultHeader("X-Tenant-Id", TenantContext.getOrDefault())`） | 两处跨服务调用（requireHomePermission / checkHomeRoomRelation）均补齐 |
| 9 | `AiMysqlRecordWriter` 3 条 UPSERT 首位加 `tenant_id` + `ON DUPLICATE KEY UPDATE tenant_id=VALUES(tenant_id)`；6 处 `update` 传 `TenantContext.getOrDefault()` | 实现 | `AiMysqlRecordWriter.java:26-43`/`:46-58`/`:61-74`（3 SQL 首位 `tenant_id`，update 段 `tenant_id = VALUES(tenant_id)` 见 `:31/:51/:66`）；6 处 `jdbcTemplate.update`：`:98-113`、`:123-133`、`:143-154`（3 save）+ `:177-192`、`:204-214`、`:226-237`（3 replay），均以 `tenantId` 为首参 | 占位符/列数一致（diagnosis 13、feedback 8、case 9，见 §3.2）；裸 JDBC 显式写租户，绕开 MyBatis-Plus 拦截器 |
| 10 | `OtaUpgradeTask` 加 `@Version private Integer version` | 实现 | `OtaUpgradeTask.java:44-46`（`@Version private Integer version;`） | 与 `V1_1_15` 迁移列对应；乐观锁拦截器已在 `MybatisPlusConfig.java:54` 装配 |

## 3. 客观事实核验

### 3.1 唯一键「旧名→新名」逐字对照与超集判定（批次A）

| 对象 | 旧键（逐字，来源） | 新键（逐字） | 新键是否旧键超集（放宽） | DROP 目标存在性 |
|---|---|---|---|---|
| `product_info` | `uk_product_key (product_key)` — `V1_0_0__baseline.sql:13` | `uk_product_info_tenant_key (tenant_id, product_key)` | 是（前置 `tenant_id`） | 存在（V1_0_0） |
| `device_info`（名） | `uk_product_device_name_deleted (product_key, device_name, is_deleted)` — `V1_0_0__baseline.sql:31` | `uk_device_info_tenant_prod_name (tenant_id, product_key, device_name, is_deleted)` | 是（前置 `tenant_id`） | 存在（V1_0_0） |
| `firmware_package` | `uk_product_version (product_key, version)` — `V1_0_0__baseline.sql:67` | `uk_firmware_pkg_tenant_prod_ver (tenant_id, product_key, version)` | 是（前置 `tenant_id`） | 存在（V1_0_0） |
| `device_info`（SN） | `uk_device_sn (device_sn)` — `V1_1_3__master_identity_compat.sql:18` | `uk_device_info_sn_deleted (device_sn, is_deleted)` | 是（追加 `is_deleted`） | 存在（V1_1_3，非 V1_0_0） |
| `user_info`（home 库） | `uk_phone (phone)` — `V1_0_0__baseline.sql:11` | `uk_user_info_phone_deleted (phone, is_deleted)` | 是（追加 `is_deleted`） | 存在（V1_0_0） |
| `home_member`（home 库） | `uk_home_user (home_id, user_id)` — `V1_0_0__baseline.sql:47` | `uk_home_member_home_user_deleted (home_id, user_id, is_deleted)` | 是（追加 `is_deleted`） | 存在（V1_0_0） |
| 平台级三键 | `uk_global_device_id` / `uk_auth_identity`（`V1_1_3:17,19`）、`uk_package_id`（`V1_0_0:66`） | 不变 | —（未被 `V1_1_14` 触碰） | 保留 |

补充核实：
- **DROP 目标未被中途改名/删除**：全量扫描 `db/migration/**` 的 `DROP INDEX/DROP KEY/RENAME INDEX` —— 仅有 `V1_0_2:10 uk_home_id`、`V1_0_4:4 idx_home_name`，**无任何迁移**触碰上述 6 个旧键，故 `V1_1_14`/`V1_0_8` 的 `DROP INDEX` 目标确凿存在（否则迁移必失败）。
- **新增列已具备**：`tenant_id` 由 `V1_1_13__multi_tenant.sql:40-58`（product_info/device_info/firmware_package/ota_upgrade_task）与 `V1_0_7__multi_tenant.sql:25-39`（user_info/home_member）补齐；`is_deleted` 在各基线表均存在（如 `V1_0_0__baseline.sql:11,29,64`）。
- **「放宽」结论成立**：6 处新键均为旧键超集（前置 `tenant_id` 或追加 `is_deleted`），既有数据 `tenant_id` 默认 `'platform'`，不会产生重复键冲突，与 ADR-0009「无需数据清理」一致。

### 3.2 批次C 一致性核验

- **占位符/列数一致性**：`tenant_id` 加入后，3 条 UPSERT 的列数与 `?` 数、传参数一致（diagnosis 13、feedback 8、case 9），首参均为 `TenantContext.getOrDefault()`（`AiMysqlRecordWriter.java:98-113/123-133/143-154/177-192/204-214/226-237`）。
- **乐观锁装配**：`MybatisPlusConfig.java:45`（`TenantLineInnerInterceptor`）与 `:54`（`OptimisticLockerInnerInterceptor`）均已装配，`@Version` 生效前提满足。

### 3.3 观察项（非阻塞；均不构成 AC「缺失/偏离」，如实列出）

- **O1（整洁性）**：`WorkOrderResolveRequest.java:9-11` 仍保留 `operator`（`@NotBlank`）字段。`resolveWorkOrder` 已改用 `currentOperator()` 并忽略请求体 `operator`（返回值不再采信客户端），**安全意图（防伪造 identity）已达成**；残留字段仅使客户端仍需携带该字段（其值被忽略）。判为**非阻塞整洁性缺口**，建议后续一并删除该字段与其校验。
- **O2（读过滤保留）**：`OpsAdminController.java:109` `listWorkOrders` 保留 `@RequestParam(required=false) String assignee`。该参数为 GET 列表的**查询过滤**，非写端点身份参数，与本 AC 的「写端点身份改由上下文取」不冲突，判为**合理保留**。
- **O3（文档漂移）**：`docs/adr/0005-platform-role-access-control.md:22,44` 仍称权威实现位于 `aiot-device-service`，且「本文不改 `aiot-common`」；实际已下沉至 `aiot-common`（`RequirePlatformRole*`/`PlatformRoleService`）。实现正确，但 **ADR-0005 未同步**，属文档↔代码漂移，建议补一条 ADR 修订或注明下沉留痕。
- **O4（口径边界）**：`ai_*` 三表的去重唯一键 `uk_ai_diagnosis_record_event_scene (event_id, scene_type)` / `uk_ai_feedback_record_diag_operator (diagnosis_id, operator_id)`（`V1_1_11:43,64`）**不含 tenant_id**，故 `ON DUPLICATE KEY UPDATE` 的去重范围仍为平台全局。BO-4 的 AC 仅要求「显式写入 tenant_id」，未要求改去重键口径，故**不判偏离**；但此为「写入了租户、去重仍全局」的口径不一致点，建议登记为后续一致性议题。
- **O5（BO-8 静默降级结论）**：`DeviceSecretCodec` 单参构造器（`:81-83`）是公共 API，等价 `secretRequired=false`。经全仓检索 `new DeviceSecretCodec(` **仅出现在测试**（`DeviceSecretCodecTest`、`AuthServiceImplTest`、`DeviceServiceImplTest`、`ProvisionServiceImplTest`），**无生产直构路径**；生产经 Spring `@Autowired` 两参构造注入，默认 `true`。`application-common.yml:126-130` 仅在 `dev,test` profile 置 `false`（注释显式声明），staging/prod 保持默认 `true` fail-fast。**结论：生产环境不存在静默降级；单参构造器为潜在误用「footgun」（公共可见、易被误用），建议收窄可见性或加 `@Deprecated`/告警，属加固建议而非 AC 缺陷。**
- **O6（核验限制）**：本 Agent 只读、无 exec 工具，无法实跑 `git diff`。第 7 项「移除 `@RequestParam operator/assignee`」以**终态**核验（写端点确无该 `@RequestParam`，身份取自上下文），未见残留写端点参数；如需对「移除动作」本身留增量证据，另附主 Agent 的 `git diff` 片段。

## 4. 独立验证证据（主 Agent 机械实跑）

- **ADR 门禁**：`bash scripts/check_adr_gate.sh` → `== 结果：ADR PASS ==`（rc=0）；变更文件 262、边界类 47，覆盖证据命中既有 ADR。
- **Spec Review 门禁**：`bash scripts/check_spec_review_gate.sh` → `SPEC_REVIEW PASS`（rc=0）；本报告引用基线 HEAD `aa19818`。
- **单元测试 / 构建**：见下方「§5 构建与测试证据」。

## 5. 构建与测试证据

主 Agent 实测（`2026-12-22`，本地 zsh）：

| 命令 | 结果 |
|---|---|
| `mvn -pl aiot-common,aiot-device-service,aiot-rule-engine,aiot-db-migrator -am -DskipTests compile` | `BUILD SUCCESS`（rc=0，Total time 5.4s） |
| `mvn -pl aiot-common test` | `Tests run: 146, Failures: 0, Errors: 0, Skipped: 0` → `BUILD SUCCESS` |
| `mvn -pl aiot-rule-engine test` | `Tests run: 135, Failures: 0, Errors: 0, Skipped: 0` → `BUILD SUCCESS`（含 `RuleArchitectureTest` 4/4） |
| `mvn -pl aiot-device-service test` | `Tests run: 141, Failures: 0, Errors: 0, Skipped: 0` → `BUILD SUCCESS`（含 `DeviceArchitectureTest` 4/4） |

- **未实跑项（诚实声明）**：`./aiotctl migrate --db all`（Flyway `validate`/`migrate`）需在线 MySQL，当前环境未提供，故未实跑；迁移「DROP 目标存在性 / 新键为旧键超集」已由 §3.1 静态核验覆盖，且全部为放宽变更（无数据清理窗口）。

## 6. 结论

- AC 对齐率 = 10 / 10 = **100%**；判定分布：实现 10、缺失 0、偏离 0。
- 未发现「缺失」或「偏离」项；§3.3 各观察项均为**非阻塞**（整洁性 / 文档漂移 / 口径边界 / 加固建议 / 核验限制），不改变 AC 达成结论。
- **SPEC_REVIEW PASS**

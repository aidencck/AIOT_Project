# Spec Review — 商业化 T1/T2/T3 边界类变更 AC 对齐报告

- 报告目的：对照 `docs/tasks/COMMERCIALIZATION_CORE_TASKS.md`（T1/T2/T3 验收谓词）与 `docs/adr/0014-commercialization-metering-and-self-service-scope.md`，独立核验本次**边界类** diff 是否落地，逐条判定「实现 / 缺失 / 偏离」。
- 基线：HEAD `6bff7d3`（工作区未提交）。
- 产出者：spec-reviewer（独立验证 Agent）。
- AC 来源说明：本轮整改无对应 Sprint AC，以 `docs/tasks/COMMERCIALIZATION_CORE_TASKS.md` 各任务「验收谓词（可机检）」为验收标准；裁决留痕见 `docs/adr/0014-commercialization-metering-and-self-service-scope.md`。

## 1. 边界类变更清单（触发本门禁）

| 边界类文件 | 类别 | 关联验收项 |
|---|---|---|
| `aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_21__commercial_metering.sql` | 迁移（涉 DDL，`db/migration/**`） | T1 计量底座 |
| `aiot-device-service/src/test/java/com/aiot/device/controller/TenantControllerAuthContractTest.java` | 越权/契约测试 | T2 租户自助开通 |

> 同批非边界类变更（计入 AC 对齐，不触发边界门禁）：`aiot-device-service/.../{service,service/impl,entity,mapper,repository,metrics}/**`（T1 计量 + T3 激活）、`TenantController.java`（T2 端点）、`TenantService{,Impl}.java`、`ProvisionServiceImpl.java`、`DeviceCommandServiceImpl.java`、`TenantIsolationInterceptorTest.java`、`application.yml`、`monitoring/prometheus/**`、`scripts/check_metering.sh`。

## 2. 逐条验收判定

| 验收项（任务卡谓词） | 判定 | 证据（文件/测试/门禁） | 说明 |
|---|---|---|---|
| T1 `check_metering.sh` rc=0 | 实现 | `bash scripts/check_metering.sh` → `{"predicate":"metering_base_ready","value":"9/9","threshold":"9","pass":true}` rc=0 | 迁移三表 + 服务接口/实现 + 三方法名可 grep |
| T1 计量表存在（Flyway 可达） | 实现 | `V1_1_21__commercial_metering.sql`：`usage_metering`（`uk_usage_metering_tmk (tenant_id,metric_key,meter_period)`）/`tenant_plan`/`tenant_quota` | 无外键 + utf8mb4 + 逻辑删除，尾附对称 DROP 回滚 |
| T1 GAP-01/02/03 evidence 可达 | 实现 | `docs/tasks/EVIDENCE_COMMERCIAL_METERING.md`（逐条挂 `MeteringServiceImpl` 方法锚点） | 幂等累加 / 超配不扣减边界放行 / 账单导出 |
| T2 跨租户越权用例 100% 拦截 | 实现 + 测试覆盖 | `TenantIsolationInterceptorTest`（8 用例，含自助开通越权 4/4=100% 拦截）；`*Tenant*` 38/38 全绿 | 自助开通路径未挂 `@RequirePlatformRole`，但归属校验与 fail-closed 由拦截器保障 |
| T2 既有平台 CRUD 授权零改动 | 实现 | `TenantController.java` diff 纯 `+`（新增 `POST /api/v1/tenants/self-service`，`@ResponseStatus(201)`；既有 5 路径不动） | 分离写面，不削弱原平台管理员鉴权 |
| T3 漏斗五段有 SSOT 段数 ≥1 | 实现 | `docs/tasks/EVIDENCE_GROWTH_FUNNEL.md`：`funnel_coverage 0/5 → 1/5`；`tenant_activation_rate` / `tenant_activation_total`（`TenantActivationMetrics`）接入 Prometheus | activation 判据 = 首台设备接入 ∧ 首条命令闭环；`compute` 原子去重（每租户至多 +1） |

## 3. 独立验证证据

- 定向单测：`MeteringServiceImplTest`（7）、`TenantActivationServiceTest`（6）、`TenantIsolationInterceptorTest`（+3，共 8）、`TenantServiceImplTest`（+3）、`TenantControllerAuthContractTest`（+1，共 5）。
- 门禁：`check_metering.sh` rc=0；`check_api_doc_drift.sh` NO DRIFT（端点 117/117=1.0）；`check_capability_closure.sh` NO DRIFT；`check_adr_gate.sh` / `check_spec_review_gate.sh` 由本报告 + ADR-0014 覆盖边界文件与 HEAD `6bff7d3`。

## 4. 结论

- T1/T2/T3 判定**实现**：计量底座可机检（rc=0）、自助开通越权 100% 拦截、漏斗 activation 段有 SSOT（1/5）。
- 无「缺失」项；「前端口径」在 T2 为已知 gap（自助注册视图待建，用户任务 ACC-17 标 `partial` 并留 gap），非阻塞。
- 判定：**SPEC_REVIEW PASS**。

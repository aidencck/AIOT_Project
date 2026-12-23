# 商业化核心任务卡（Commercialization Core Tasks）

> 决策依据：`docs/adr/0014-commercialization-metering-and-self-service-scope.md`（商业化由边界外冻结转为 P0 建设范围）。
> 能力锚点：`.trae/governance/capability-register.json` id=`commercial-metering`（closed；门禁 `scripts/check_metering.sh`）。
> 度量口径：`.agents/product-metrics-card.md`（GAP-01..GAP-04）；战略口径：`.agents/product-strategy.md` §2.2/§3.1。
> 任务、验收谓词、证据锚点、依赖、执行 Agent、风险等级如下。验收谓词须**可机检**；风险等级取「可逆 / 不可逆（涉 DDL，需人工审批）」。

---

## T1 计量底座（用量计量 + 采集 + 配额）

| 项 | 内容 |
|---|---|
| 任务 id | T1 |
| 目标 | 建商业化计量底座，覆盖 GAP-01（用量计量事实源）/GAP-02（订阅/套餐事实源）/GAP-03（计费/账单导出）；新增能力 `commercial-metering` 并挂门禁 |
| 交付物 | ① Flyway 迁移：用量计量表（含 tenant_id、计量维度、周期）+ 套餐/配额表；② 计量采集链路（关键事件 → 用量累加）；③ 配额校验（超配拦截）；④ **门禁脚本 `scripts/check_metering.sh`（已建，`metering-guard` 接线，rc=0）**；⑤ GAP-01/02/03 的 evidence 文件 |
| 验收谓词（可机检） | `bash scripts/check_metering.sh` rc=0 ∧ 计量表存在（`aiot-db-migrator` Flyway 迁移可达） ∧ GAP-01/02/03 evidence 全部可达 |
| 证据锚点 | `scripts/check_metering.sh`；`docs/adr/0014-commercialization-metering-and-self-service-scope.md`；`.agents/product-metrics-card.md`（GAP-01/02/03）；`aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_21__commercial_metering.sql` |
| 依赖 | ADR-0014；多租户隔离（`docs/adr/0004-multi-tenant-isolation.md`，tenant 维度复用）；`aiot-db-migrator` Flyway |
| 建议执行 Agent | architecture-architect（设计边界）→ backend-architect（实现） |
| 风险等级 | **不可逆**（涉 DDL，须走 `aiot-db-migrator` Flyway + **人工审批**） |

---

## T2 租户自助开通（降低复制成本）

| 项 | 内容 |
|---|---|
| 任务 id | T2 |
| 目标 | 在 `aiot-device-service` 增加租户自助注册/开通路径，使新增客户无需平台管理员人工建租户 |
| 交付物 | ① `TenantController` 自助注册/开通端点（保留既有 `@RequirePlatformRole` 的租户 CRUD 路径不变）；② 跨租户越权测试用例（自助开通不得越权访问他租户资源） |
| 验收谓词（可机检） | 跨租户越权用例 **100% 拦截**（新增/扩展 `TenantIsolationInterceptorTest` 用例断言越权请求 100% 被拒） |
| 证据锚点 | `aiot-device-service/src/main/java/com/aiot/device/controller/TenantController.java:59-63`（现状 `@RequirePlatformRole`）；`aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_13__multi_tenant.sql`；`aiot-common/src/test/java/com/aiot/common/tenant/TenantIsolationInterceptorTest.java` |
| 依赖 | ADR-0004 多租户隔离（已 closed）；P0 账号体系（`user-home-rbac`） |
| 建议执行 Agent | backend-architect |
| 风险等级 | 可逆（API 变更 + 测试用例，可回滚；须守 `.cursorrules` 安全红线：涉 `resourceId + homeId(tenantId)` 二次校验归属、`/api/**` 默认鉴权） |

---

## T3 增长漏斗埋点（activation + Prometheus）

| 项 | 内容 |
|---|---|
| 任务 id | T3 |
| 目标 | 新增租户激活事件埋点并对接 Prometheus，使漏斗「激活」段可度量，对齐 GAP-04 |
| 交付物 | ① 租户激活事件埋点（定义 = 首台设备接入 ∧ 首条命令闭环 desired→ack→影子收敛）；② `tenant_activation_rate` 指标接入 Prometheus（Micrometer） |
| 验收谓词（可机检） | 漏斗五段有 SSOT 段数 **≥1**（activation 段 `tenant_activation_rate` 可计算，源 Prometheus 指标存在） |
| 证据锚点 | `.agents/product-metrics-card.md`（GAP-04 / §2 激活段）；`.trae/governance/capability-register.json`（`device-lifecycle` + `command-control-loop` 已 closed，缺事件埋点）；监控接入 `monitoring/prometheus/**` |
| 依赖 | `device-lifecycle` 与 `command-control-loop`（均已 closed）；T1 计量事实源（变现段后续对齐） |
| 建议执行 Agent | backend-architect（埋点）→ devops-architect（Prometheus 接入） |
| 风险等级 | 可逆（埋点可关停，不影响业务正确性） |

---

## 依赖关系与推进顺序

- T1 → T2 → T3（T3 的 activation 埋点弱依赖 T1 计量维度；T1 为变现段硬前置，不可逆，须先冻结设计再落 DDL）。
- 落地后须同步：`.trae/governance/capability-register.json`（`commercial-metering` closed 状态）+ `docs/PROJECT_STATUS.md` + `docs/wiki/capability-matrix.md`（`check_capability_closure.sh` 判漂移）。

## 执行期发现（收尾回填）

> 按 `.trae/knowledge/known-risks.md`「执行期发现台账（F 行）」约定，每轮任务收尾汇总；无发现时显式声明「本轮无发现」。

- 本轮无发现。

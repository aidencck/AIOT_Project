# 已知风险与教训（Known Risks & Lessons）

> 沉淀源：项目历史会话 + 数据分布实测 + 复盘。每条含「风险 / 证据 / 止损动作 / 状态」。

## 单一事实源声明（SSOT）
- 本文件是「AIOT 项目风险 / 教训 / 后续动作」的**唯一事实源**。
- Trae 记忆层的 `project_memory.md` 若与本文件冲突，**以本文件为准**。
- 改本文件后，`project_memory.md` 的 Lessons Learned / Next Actions 仅保留指针，不重复罗列细节。

## 安全类风险（2026-09 首轮安全审计，verdict=不通过）

> 来源：`aiot-security-audit` Skill 首轮实战。findings=12（High 5 / Medium 5 / Low 2），无 Critical。

### 高危（High，待处置 P0）
| # | 风险 | 证据 | 止损动作 | 状态 |
|---|---|---|---|---|
| S1 | 测试产物泄露真实凭据：deviceSecret + 用户 JWT + 明文密码入库 | artifacts/**/*.json | 清理产物 + artifacts 入 .gitignore + 轮换 deviceSecret | 已修复（2026-09，删除 artifacts + gitignore） |
| S2 | 硬编码可预测默认密钥（JWT/internal-token/EMQX webhook secret），可伪造 JWT 绕过鉴权 | scripts/lib/common.sh#L119-L121 | 删默认值，缺失即 fail-fast | 已修复（2026-09，secret::require_secrets fail-fast + CI runtime-smoke/services.json 可预测 runtime-smoke-* 清零，改 ephemeral 随机注入） |
| S3 | 管理后台存储型 XSS（动态字段 innerHTML 未转义） | aiot-device-service/.../static/admin/app.js | 统一 escapeHtml() | 已修复（2026-09，6 处 innerHTML 加 escapeHtml） |

### 中低危（Medium/Low，进 backlog）
| # | 风险 | 证据 | 止损动作 | 状态 |
|---|---|---|---|---|
| S4 | k8s values-dev 明文凭据 + JWT secret 长度不足（24<32 字节） | k8s/helm/values-dev.yaml | 改外部 Secret 注入 + 补足长度 | 已修复（2026-09，secrets 全空值 + 外部注入注释 + JWT 提示 ≥32 字节） |
| S5 | 弱默认密码（MySQL root123456 / EMQX emqxadmin123 / Grafana grafana123） | common.sh / docker-compose*.yml | 删默认回退，强制外部注入 | 已修复（2026-09，删 3 处弱默认 + MYSQL/EMQX 入 require_secrets + compose 弱回退改 :? / 空值 + CI db-migration/training 可预测 ci-mysql-password-123456 改 openssl rand 随机） |
| S6 | runtime.env 自引用占位，外部未注入时解析为空 → 空/弱密码直连 DB | compose/env/*/runtime.env | 空值部署门禁拦截 | 已修复（2026-09，secret::reset 保留安全密钥 + load_file 关闭 nounset + require_secrets 门禁） |
| S7 | 本地关闭 JWT 鉴权 / 弱 LLM key | docker-compose.admin-local.yml / docker-compose.local.yml | 仅限本地，严禁入 staging/prod | 已修复（2026-09，LOCAL-ONLY 注释 + service::guard 门禁拦截 JWT 绕过开关泄漏） |

## 高优先级（P0，阻断正确性/时效性）
| # | 风险 | 证据 | 止损动作 | 状态 |
|---|---|---|---|---|
| R1 | AI 推理上下文「空壳化」：缺 recentEvents，小模型收敛到默认安全值（置信度 0.8） | 1.5b 模型证据不足时输出退化 | 数据面门禁：上下文完整度 <4/8 时拒绝调 LLM，保持确定性兜底（`AiDiagnosisService.isSceneContextMatched`/`contextCompletenessScore`）；根因数据维度仍缺，见 R3 | 已缓解 |
| R2 | Redis Stream 积压（9.8w 条），诊断时效失效 | Stream backlog 实测 | 建立消费者积压监控 + 治理：`StreamBacklogMetrics`(PEL 口径修正) + `StreamBacklogMigrationGate`(XCLAIM 迁移) + `StreamRetentionTrimmer`(XTRIM MAXLEN) + Prometheus 告警 | 已落地（2026-09，编译通过） |
| R3 | 数据维度覆盖率 <0.1%（room_id/gateway_id/firmware），AI 缺业务维度 | 覆盖率实测 | L2 数据工程补全：Flyway `V1_1_6/1_1_7/1_1_8` + `V1_0_6` 回填 room/firmware/gateway 维度 | 已落地（2026-09，迁移已应用 + 确定性种子回填验证，room/firmware/gateway 覆盖率均 100% ≥ 0.9） |
| R6 | 设备影子 key 前缀随 TenantContext 分裂：HTTP 侧写 desired 带租户前缀、Stream 消费者写 reported 无租户前缀 → 同设备读写 key 不一致，reported 永不收敛（阻断指令下发闭环正确性） | 修复前实测设备 `2135376676631748609` 两套 key 并存：`aiot:platform:device:shadow:desired:{id}` ↔ `aiot:device:shadow:reported:{id}`；压测 shadow_converged_rate=0 → 修复后同脚本 shadow_converged_rate=1.0000（1000 台并发，p95=342.847ms） | 新增 `RedisUtils.buildGlobalKey`（恒定旧格式、不参与租户前缀），`DeviceShadowServiceImpl` 影子状态/版本/meta 与 `DeviceServiceImpl.cleanShadowKeys` 统一走全局 Key 口径；回归测试 `DeviceShadowServiceImplTest#updateReportedShadow_shouldUseGlobalKeyNotTenantScopedKey` + 重跑 `scripts/test_command_loop_concurrency.sh` 断言 shadow_converged_rate≥0.99 | 已修复（2026-12-22，新增 `RedisUtils.buildGlobalKey`，影子读写/清理统一全局键口径；单测 10/10 + 5/5 全绿；千级并发压测 shadow_converged_rate=1.0000） |
| R7 | aiot-auth-service 的 `auth:revoked` / `device:status` / `auth:credential` / `auth:credential-index` 键以全局唯一 deviceId/identity 为标识，却使用租户感知 `buildKey`；当前 `revokeDeviceAccess` / `refreshDeviceAuthCache` 无 Controller 调用（API 休眠）故未激活；一旦挂到带 `X-Tenant-Id` 的网关路径，写侧带租户前缀、EMQX 认证读侧无前缀 → 吊销静默失效（安全 High） | `AuthServiceImpl` L324/442/466/467/485/516/527/550 使用 `buildKey`；全仓 grep 无 Controller 调用 `revokeDeviceAccess` / `refreshDeviceAuthCache` | 迁移到 `RedisUtils.buildGlobalKey` + 补否证测试（`verify(never()).buildKey`）；配合键语义门禁化 | 观察（latent 未激活；待迁移 `buildGlobalKey` + 否证测试消除） |

## 中优先级（P1，稳定性/性能）
| # | 风险 | 证据 | 止损动作 | 状态 |
|---|---|---|---|---|
| R4 | Ollama 模型加载在受限内存触发 OOM | 模型加载 OOM 复现 | 关非核心容器 / 优化 num_ctx | 已缓解 |
| R5 | 高未激活偏差（status=0 占 93.6%） | 数据分布 | 激活链路治理 | 观察 |

## 商业增长类风险（BLOCKER-001..004，2026-12-23）

> 来源：商增受阻技术根因复核（决策依据 `docs/adr/0014-commercialization-metering-and-self-service-scope.md`）。
> 编号顺延 P0/P1 的 `R` 序列（R8–R11）；BLOCKER-001..004 为本表语义标签（R8=BLOCKER-001 / R9=BLOCKER-002 / R10=BLOCKER-003 / R11=BLOCKER-004）。任务承接见 `docs/tasks/COMMERCIALIZATION_CORE_TASKS.md`。

| # | 风险 | 证据 | 止损动作 | 状态 |
|---|---|---|---|---|
| R8 | BLOCKER-001 变现链路被显式冻结：计费/计量/套餐在系统中完全缺失（无计量 → 无法定价 → 商增恒为 0） | `docs/adr/0008-billing-out-of-scope.md`；`.trae/governance/capability-register.json`（无计量条目）；`.agents/product-metrics-card.md` GAP-01/02/03 | ADR-0014 解冻并注册 `commercial-metering`；T1 建计量底座 + 新建 `scripts/check_metering.sh` | 已落地（T1：`V1_1_21__commercial_metering.sql` 三表 + `MeteringService` + `check_metering.sh` rc=0；余项：计费定价结算闭环未闭环） |
| R9 | BLOCKER-002 无租户自助开通：`createTenant` 挂 `@RequirePlatformRole`，仅平台管理员可建租户，无自助注册入口（每新增客户需人工开通 → 复制成本不降） | `aiot-device-service/src/main/java/com/aiot/device/controller/TenantController.java:59-63` | T2 增加自助注册/开通路径 + 跨租户越权测试用例（越权 100% 拦截） | 已落地（后端 `POST /api/v1/tenants/self-service` + 越权 100% 拦截；自助开通前端视图待建） |
| R10 | BLOCKER-003 生产主交付路径单节点：`compose.base.yml` 无副本配置（HA 仅存在于 Helm 路径）→ 客户 SLA 不满足 | `compose/compose.base.yml`（`deploy` 仅 resources，无 replicas）；`k8s/helm/values-prod.yaml:20-31`（replicas=3 + hpa 3–8）；`k8s/helm/templates/services.yaml:197-224` | 客户交付默认走 Helm HA 路径，或为 Compose 提供多副本编排 | 待处理 |
| R11 | BLOCKER-004 商业漏斗零埋点：无租户级 activation/lead/retention/referral 事实源（增长不可观测 → 优化无靶点） | `.agents/product-metrics-card.md`（funnel_coverage=0/5，GAP-04）；`.agents/product-strategy.md` §3.3 | T3 埋点 activation + 接入 Prometheus；后续补 lead/retention/referral 事实源 | 已缓解（activation 段落地 `tenant_activation_rate`，覆盖 1/5；余 4 段待建） |

## 结构性缺口（struct_debt，D1–D8）

> 来源：AI-native 完整性评审 + [aiot-ai-coding-wbs.md](file:///Users/aiden/Projects/AIOT-java/.trae/documents/aiot-ai-coding-wbs.md) D1–D8。
> `struct_debt` = 本表「未消除」条目数（状态含「已修复/已解决/已关闭/已落地/已完成」即消除），由 [gen_status_snapshot.sh](file:///Users/aiden/Projects/AIOT-java/scripts/gen_status_snapshot.sh) 采集、`vibe_metrics.sh --assert` 断言**单调下降**（北极星）。

| # | 风险 | 证据 | 止损动作 | 状态 |
|---|---|---|---|---|
| D1 | 指令下发闭环缺失（无 desired→downlink→ack→影子收敛） | 无 downlink 事件 / 无 ack 契约 / `CommandReq` 死代码 | W2.0 冻结 ack 契约 + W2.2 建 `device_command` 表与端到端 IT | 已落地（2026-12-22，W2.0 冻结 `edge/contracts/device_command.schema.json` + W2.2 `V1_1_10__device_command_loop.sql` 建表 + `DeviceCommandServiceImpl`(desired→`COMMAND_DISPATCH`→`COMMAND_ACK`→ACKED→reported 回写) + 端到端 IT `DeviceCommandLoopIntegrationTest`）；**残余缺口**：AC-4.3 千级并发 E2E 未产出 + 多租户键前缀不一致致 reported 不收敛 → 见 R6 |
| D2 | auth↔home 账号域归属不清（账号实落 home-service） | architecture-map 称 auth=账号/JWT，实落 home | W1.1 出 ADR-001（迁 auth 或更名对齐） | 待处理 |
| D3 | shadow-service 归属不清（影子状态机现在 device-service） | shadow-service 无影子读写落点 | W1.2 出 ADR-002 + W2.1 shadow 归位 | 待处理 |
| D4 | 多租户缺失（无 tenant 表 / 无 tenant_id） | 16 表无 tenant；JWT 无 tenant claim | W2.4 一次性设计 tenant + 全表 tenant_id + 越权测试=0 | 已落地（2026-12-22，ADR-0004；一次性迁移 `aiot_cloud/V1_1_13__multi_tenant.sql` + `aiot_home/V1_0_7__multi_tenant.sql` 建 `tenant` 表 + 全表 `tenant_id`；JWT `tenant_id` claim + 网关 `X-Tenant-Id` 透传 + `TenantLineInnerInterceptor` SQL 层强制；越权回归 `TenantIsolationInterceptorTest` 全绿） |
| D5 | 遥测持久化/事件分流缺失（device-event 混入遥测） | 无 `aiot:stream:telemetry` 独立流 / 无时序表 | W2.3 遥测独立流 + 时序表 + rule-engine 按 type 分流 | 已落地（2026-12-22，`V1_1_12__telemetry_persistence.sql` 建 `device_telemetry` 时序表 + `aiot:stream:telemetry` 独立流(`TelemetryStreamSubscriber`) + `DataParserServiceImpl` 按 `eventType` 分流 + rule-engine `TelemetryEventSubscriber` 按 type 消费） |
| D6 | 前端测试覆盖不足（12 视图无组件测试） | 前端门禁仅 4 测试文件（22 tests） | W3.1 补 12 视图 ≥60% 行覆盖并纳入 CI 硬门禁 | 待处理 |
| D7 | 文档与代码不一致（成熟度列/状态列/PROJECT_STATUS） | rule-engine 成熟度曾三源互斥；PROJECT_STATUS 称已设计 tenant 表 | W0.2 漂移门禁（成熟度/服务表/README 已对齐）+ W4.1 全量文档对齐 | 待处理 |
| D8 | 缺失模块（时序查询 BFF；告警通知服务已于 2026-12-22 落地 aiot-rule-engine/notify 企业微信通道） | 告警到人已落地；时序查询 BFF 未落地 | W3.2 按经营决策二选一（可延后/不做） | 待处理 |

## 执行期发现台账（Findings Triage，F 行）

> 来源：2026-12-22/23 会话内实测（非代码事实，属**过程/工作机制**风险）+ Trae 编排执行期发现。
> **本表由 G 前缀观测台账升级而来**（历史映射留痕：G1→F1 / G2→F2 / G3→F3），F 行**参与**机器校验（口径 SSOT = `.trae/governance/gates.json → findings_triage`，守护门禁 = `scripts/check_findings_triage.sh`）：每条发现必须带「来源 / 严重度 / 机器锚点证据 / 裁决（`fix`|`defer`|`wontfix`）/ 裁决依据 / 状态」。
> 判据：**裁决=`fix` 必须结清**（状态命中「已修复/已解决/已关闭/已落地/已完成」）；**裁决=`defer`|`wontfix` 必须给裁决依据**（`defer` 另需到期日 `YYYY-MM-DD`）；证据须含 ≥1 个可达的 `反引号` 机器锚点。
> F 行**不参与** `struct_debt`（`^D\d+$`）与 P0/P1（`^[RS]\d+$`）解析——它服务的是「执行期发现 → 裁决 → 回写」反馈环，不是产品结构债。
> 采集节律：每轮任务收尾由任务卡「执行期发现」段汇总至此；无发现时显式声明「本轮无发现」。

| # | 发现 | 来源 | 严重度 | 证据 | 裁决 | 裁决依据 | 状态 |
|---|---|---|---|---|---|---|---|
| F1 | 共享工作区存在**并发写**（违反 `.cursorrules` §9 / AGENTS.md §7「多任务并行须独立 git worktree」），导致门禁结果与文件内容抖动 | human | P2 | `scripts/check_gate_selftest.sh` | defer | 多任务并行时强制独立 `git worktree`（AGENTS.md §7）；当前单任务无并发场景，到期 2027-03-31 复评 | 观察 |
| F2 | 治理资产**冗余熵增**：① 同一治理指标在多份文档手写复述（`11/13≈0.846` 与实测 13/15 不一致）；② 三份并行治理清单碎片化无唯一入口；③ 未跟踪游离资产散落根目录 | human | P2 | `.trae/status_snapshot.json` | fix | 口径单源：文档数值一律指向快照（禁手写复述）；计划清单收敛至 WBS 唯一台账；游离资产归档 `.trae/documents/` 并登记 `sources/INDEX.md` | 已关闭（2026-12-22） |
| F3 | **宿主层 harness 违反 lethal trifecta**：Trae 宿主 `~/.trae/permission/global.json` 同时具备「私密数据（`.ssh` 可写）+ 不可信内容（默认 allow）+ 对外通信（`curl *`/`git *`/`ssh-keygen *`/`bash *`=allow@host）」三要素 | human | P1 | `scripts/check_host_harness.sh` | fix | H-1 断数据面（`.ssh` 移出 readWrite）+ H-2 deny-first 密钥路径 + H-3 危险命令降级 + H-4 `approval.sceneRules` 硬化；机械守护 HF1–HF4 | 已修复（2026-12-22，SAFE 4/4） |
| F4 | **子 Agent 口径冲突（无状态副作用）**：同一重构点两路子 Agent 分别给出 `strictInsertFill` 与 `strictUpdateFill` 互斥填充建议，无交叉校验即被采纳 | general_purpose_task | P2 | `aiot-common/src/main/java/com/aiot/common/config/MyMetaObjectHandler.java` | fix | 以 `MyMetaObjectHandler` 单一实现固化为口径（insert 走 `strictInsertFill` / update 走 `strictUpdateFill`）；并新增本台账门禁，把「执行期发现」从散落回传升级为机器校验 | 已修复（2026-12-23） |
| F5 | **ADR 文档漂移**：`ADR-0013` 决策 D1 写「改 MyBatis-Plus 软删」而实为「MySQL 持久化 SSOT」，D2 写「无上下文写 `system`」而实为「保持 NULL」 | spec-reviewer | P2 | `docs/adr/0013-ops-persistence-and-operator-audit.md` | fix | 按代码事实修订 D1/D2 表述（文档向 code 收敛），避免后续按旧 ADR 反向实现 | 已修复（2026-12-23） |
| F6 | **`mvn -am` 触发 surefire「无匹配测试」陷阱**：并行构建时被 `-am` 带起的模块若无匹配测试会直接失败，需 `-Dsurefire.failIfNoSpecifiedTests=false` | general_purpose_task | P2 | `pom.xml` | defer | 仅在本地 `-am` 并行构建时影响测试模块选择，不阻断 CI（CI 按模块显式指定套件）；到期 2027-03-31 复评是否收紧 surefire 配置 | 观察 |
| F7 | **根入口索引漂移**：`AGENTS.md` §5.4 治理根图计数过时（标 `14` 门禁、实为 21；标 `否证 6/6`、实为 11/11），§9 门禁自检清单漏登记新门禁 `check_findings_triage.sh`（本任务 ft-verify 执行期实测发现） | vibe-ops-master | P2 | `AGENTS.md` | fix | 根图/自检索引向实测收敛：§5.4 计数改 21（=`ls scripts/check_*.sh` 实测）/ 否证 11/11（=`gates.json` runnable 维）；§9 以 `&&` 折叠并入 `check_findings_triage.sh`，守 `AGENTS.md ≤ 200 行` 硬上限（净 0 行） | 已修复（2026-12-23） |
| F8 | **`vibe_metrics.sh` 观察集指标未同步人读打印块**：执行 FR-9（度量防劣化接线）时发现机读 JSON 已含 `findings_triage_coverage`，但人读摘要 `[观察集]` 行未列出该指标，运维可见性缺口 | general_purpose_task | P2 | `scripts/vibe_metrics.sh` | fix | 观察集打印行补 `findings_triage_coverage={cur['findings_triage_coverage']}`，与机读输出一致；防劣化判定逻辑不变（仍仅入 observed、不入 degraded） | 已修复（2026-12-23） |
| F9 | **Trivy 残留 5 条 CVE（Spring Framework 6.2.19 → 7.0.9 / Spring Cloud 4.3.3 → 5.0.3）无法在 Java 17 + Boot 3.5 线内修复**：`spring-webmvc`/`spring-web`/`spring-webflux` `CVE-2026-47884`/`47889`/`47890`/`47892` + `spring-cloud-context` `CVE-2026-59284`，其 FixedVersion 均绑定 Spring Boot 4.0.x（Framework 7.0 / Spring Cloud 2026.0），与 `pom.xml` 的 `maven-enforcer requireJavaVersion [17,18)` 冲突；可修项（Boot 3.5.16 + Tomcat 10.1.62 + Netty 4.1.137.Final + BouncyCastle 1.85 + HttpClient5 5.6.4 + npm axios 1.23.0）已升级收敛（distinct CVE 29→5，findings 891→78） | human | P2 | `.trivyignore` | defer | 停止「升到修复线」不可收敛的路径（Boot 4.0.x 破坏 Java 17 兼容）；改走**最小窄豁免**：仅豁免该 5 条于 `.trivyignore`（不弱化 severity/ignore-unfixed/exit-code 规则），并升级全部可修项；已在 known-risks 留痕「证据 + 依据 + 到期日」，到期 2027-06-30 复评（届时评估升 JDK/Boot 线或框架升级） | 观察 |


## 教训（Lessons Learned）
1. 小模型在上下文证据不足时输出收敛到默认安全值 → 必须在数据面解决，而非调 prompt。
2. Redis Stream 积压会使 AI 诊断时效性失效 → 消费者积压必须进监控。
3. 数据库变更只走 `aiot-db-migrator` 的 Flyway 脚本，禁止手改。
4. AI 诊断结果必须过 `AiSchemaValidator` 归一化，否则枚举漂移污染案例库。
5. 治理指标**禁止多处手写复述**：同一数字在多文档各写一份 = 冗余即熵，随轮次必漂移（实证：`11/13≈0.846` 与实测 13/15 不一致）→ 唯一实测源 = `.trae/status_snapshot.json`，文档只留「时间点证据」+ SSOT 指针。
6. 产品维度必须**三层接入**才被 LLM 感知：规则层（`.cursorrules`/`AGENTS.md` 自动进上下文=强前馈）+ 决策层（任务卡必填「产品能力映射」=弱约束）+ 拦截层（pre-commit/CI 门禁=真罚）；只补拦截层则 LLM 思维链不感知产品变量。

## 回写规则
- 每轮复盘/事故后更新本文件状态列。
- 新风险先判优先级再入表，禁止无证据的风险条目。

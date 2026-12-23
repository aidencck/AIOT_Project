---
status: current
owner: 产品负责人
audience: 技术总监 / 架构师 / 测试负责人
fact_source: .trae/status_snapshot.json + 29 条确定性门禁实测（2026-12-23）+ 6 份专项只读 Agent 报告
updated_at: 2026-12-23
---

# 产品整体验收报告 — AIOT Cloud（产品维度）

## 文档元信息

- 验收版本：`main @ 2026-12-23`
- 验收日期：`2026-12-23`
- 验收负责人：`产品负责人（多 Agent 并行验收）`
- 参与角色：`产品 / 架构 / 研发 / 测试 / 运维 / 安全 / 合规`
- 验收基准源：`.trae/status_snapshot.json` + `scripts/check_*.sh` 全量实测 + 6 个专项 Agent 报告
- 与 A08 关系：**A08 = 架构维度验收（已 Pass）；本报告 = 产品维度验收（正交）**，二者结论可并存

---

## 一页结论（30 秒）

- **是否通过：`Conditional Pass`**
- **结论摘要：** 工程机械面近乎全绿（**29 条确定性门禁 28 PASS / 1 FAIL**、构建 `BUILD SUCCESS`、能力闭环 `must_have 4/4 = 100%` + 用户任务闭环 `NO DRIFT`），**单客户私有化交付可放行**；但产品对外可交付性存在 **5 项 P0 阻断**（越权端点 / main CI 红灯 / 命令状态机无跃迁校验 / 出海合规缺口 / 万级容量天花板），**出海与多客户 SaaS 复制不可放行**。
- **风险等级：`P0`**（存在产品级阻断项）
- **是否允许上线：`有条件`** —— 单客户私有化：`是`（须先闭环 **P0-A/P0-B/P0-C**）；出海/多租户 SaaS：`否`（须先闭环 **P0-D/P0-E**）。

---

## 一、定方向（验收口径：产品可交付性）

产品验收 = 回答一个问题：**「产品对外承诺的能力，能否从入口走到结果，且有机械证据」**。据此锁定三条判据线：

| 判据线 | 口径 | SSOT / 判据 |
|---|---|---|
| ① 产品就绪（对外承诺基线） | CI 绿灯 / 内存预算 / 告警触达 / 多租户 / HA 五门禁 | `PRODUCT_STRATEGY_PRD §7` → `gates.json` → 5 门禁 |
| ② 能力与用户任务闭环 | `closed ⟺ 声明 ∧ 证据 ∧ 入口` | `capability-register.json` / `user-task-register.json` |
| ③ 六维专项（风险面） | 安全 / 一致性 / 测试 / 边界 / 性能 / 合规 | 6 个只读专项 Agent |

**非覆盖范围**：真实生产环境回归、K8s 生产集群压测、Ollama 模型质量 A/B、像素级 UI 走查。

---

## 二、收资源（多 Agent 并行分工）

> 效率来源：机械门禁（可复用、秒级）+ 6 个只读 Agent **并行投放**，各自返回带证据锚点的机读 verdict，主 Agent 只做**证据核验 + 综合裁决**（不重复扫描）。

| 维度 | 执行者 | verdict | 核心量化结论 |
|---|---|---|---|
| 产品就绪（5 门禁） | 机械门禁 | **1 FAIL** | `ci_health` FAIL；其余 4 门禁 PASS |
| 安全 | `security-auditor` | **Fail** | Critical 0 / High 5 / Medium 8 / Low 6 |
| 一致性/幂等 | `consistency-analyzer` | **Conditional Pass**（严格口径 Fail） | P0×2 / P1×3 / P2×4 |
| 测试覆盖 | `test-coverage-analyzer` | **Conditional Pass**（严格口径 Fail） | 174 文件 / 746 用例；P0 缺口 3 + 前端 8 视图 0 测试 |
| 系统边界 | `system-boundary-analyzer` | **Conditional Pass** | 8 项 High（R-A~R-H） |
| 性能 | `performance-expert` | **Conditional Pass** | 入站 p95=0.0229s；刷盘上限 500/s |
| 合规 | `compliance-checker` | **Conditional Pass**（出海口径 **Fail**） | P0 G-01~G-05 / P1 G-06~G-11 |

---

## 三、建机制（机械门禁基线 · 2026-12-23 实测）

### 3.1 全量确定性门禁

| 项 | 结果 | 证据 |
|---|---|---|
| 全量门禁 | **29 跑 · 28 PASS / 1 FAIL** | `for s in scripts/check_*.sh`；唯一 FAIL = [check_ci_health.sh](file:///Users/aiden/Projects/AIOT-java/scripts/check_ci_health.sh) |
| 构建+单测 | `BUILD SUCCESS` | `mvn -B -T1C clean test`，11/11 模块、0 失败 |
| 能力闭环 | `NO DRIFT` | [check_capability_closure.sh](file:///Users/aiden/Projects/AIOT-java/scripts/check_capability_closure.sh)：MUST_HAVE_OPEN 问题 0 项 |
| 用户任务闭环 | `NO DRIFT` | [check_user_task_closure.sh](file:///Users/aiden/Projects/AIOT-java/scripts/check_user_task_closure.sh)：ENTRY/STATUS/COVERAGE/ORPHAN 问题 0 项 |

### 3.2 产品就绪 5 门禁明细（AC 口径）

| 门禁 | AC | 实测值 | 阈值 | 判定 |
|---|---|---|---|---|
| `check_ci_health` | AC-P0-01 | `main conclusion=failure` | `success` | **FAIL** |
| `check_memory_budget` | AC-P0-07 | `7680 MiB` | `≤8192 MiB` | PASS |
| `check_alert_delivery` | AC-P0-06 | `6/6` | `6` | PASS |
| `check_tenant_coverage` | AC-P1-01 | `25/25 表` | `100%` | PASS |
| `check_ha_readiness` | AC-P1-02 | `compose_replicas=0, single-node-annotated` | `≥2` | PASS（**注解豁免**，见 P1） |

---

## 四、卡结果（验收项结果）

| 验收项 | 结果 | 证据 | 阻断类型 |
|---|---|---|---|
| 产品就绪门禁 | `Fail`（1/5 红） | §3.2；[ci-cd.yml#L213-L245](file:///Users/aiden/Projects/AIOT-java/.github/workflows/ci-cd.yml#L213-L245) | **P0-B** |
| 能力闭环（must_have） | `Pass` | `capability-register` must_have 4/4 closed；总 6/11 closed | — |
| 用户任务闭环 | `Pass` | `NO DRIFT` | — |
| 功能验收 | `Conditional Pass` | 构建 SUCCESS；量产面 5/6 链路闭环，L3 状态、L8 运维域见 P0 | P0-C |
| 安全验收 | **`Fail`** | High 5（越权/密钥/TLS/鉴权） | **P0-A** |
| 一致性验收 | `Conditional Pass` | P0×2（状态机跃迁 / TOCTOU） | **P0-C** |
| 测试覆盖验收 | `Conditional Pass` | 后端 P0 缺口 3、前端 8 视图 0 测试 | P1 |
| 系统边界验收 | `Conditional Pass` | R-A 上帝模块 / R-D Nacos 无鉴权 / R-E 单节点 | P1 |
| 性能验收 | `Conditional Pass` | 入站 p95=0.0229s/p99=0.0443s/success=1.0；刷盘 500/s | **P0-E**（万级） |
| 合规验收 | `Conditional Pass`（出海 **Fail**） | 无隐私政策/ToS/DSAR/数据驻留 | **P0-D**（出海） |
| 可观测验收 | `Conditional Pass` | 三支柱已接线；`gate_pass_rate` 偏低 | P2 |

---

## 五、缺陷与整改

### P0（产品级阻断 · 放行前必须闭环）

| # | 缺陷 | 证据锚点 | 止损动作 | 适用场景 |
|---|---|---|---|---|
| **P0-A** | **越权端点**：AI 规则 / 死信队列端点仅 `@SecurityRequirement`（鉴权），**缺 `@RequirePlatformRole`（授权）** → 任意已登录租户用户可审规则、重放/**清空死信队列** | [AiRuleController.java#L37](file:///Users/aiden/Projects/AIOT-java/aiot-rule-engine/src/main/java/com/aiot/rule/controller/AiRuleController.java#L37) · [DeadLetterController.java#L24](file:///Users/aiden/Projects/AIOT-java/aiot-rule-engine/src/main/java/com/aiot/rule/controller/DeadLetterController.java#L24)（`DELETE /api/v1/ops/dlq`）· [AiRuleDraftController.java#L21](file:///Users/aiden/Projects/AIOT-java/aiot-rule-engine/src/main/java/com/aiot/rule/controller/AiRuleDraftController.java#L21) | 三控制器类级加 `@RequirePlatformRole`；补越权回归测试 | 全部 |
| **P0-B** | **main CI 红灯**：`product-readiness-guard`（AC-P0-01）自证失败 | [ci_state.last_run.conclusion=failure](file:///Users/aiden/Projects/AIOT-java/.github/workflows/ci-cd.yml#L232-L233) | 定位 CI 失败 job 并修复；`check_ci_health` 转 success | 全部 |
| **P0-C** | **命令状态机无跃迁校验 + 草稿 TOCTOU**：`handleAck` 无非法跃迁拦截（DDL 无 CHECK）；规则草稿 Redis Hash 无唯一键 | `consistency-analyzer` P0-1/P0-2；[DeviceCommandServiceImpl.java#L146-L176](file:///Users/aiden/Projects/AIOT-java/aiot-device-service/src/main/java/com/aiot/device/service/impl/DeviceCommandServiceImpl.java#L146) | 状态机加合法跃迁白名单 + DB CHECK；草稿落唯一键 | 全部 |
| **P0-D** | **出海合规缺口**：无隐私政策/ToS/同意管理、无 DSAR 删除闭环（[UserController.java#L88-L95](file:///Users/aiden/Projects/AIOT-java/aiot-auth-service/src/main/java/com/aiot/auth/controller/UserController.java#L88) 仅软删）、无可携带导出、无 region 数据驻留 | `compliance-checker` G-01~G-05 | 补齐隐私政策/ToS + DSAR 删除 + 数据导出 + 数据驻留方案 | 出海 / 多租户 SaaS |
| **P0-E** | **万级容量天花板**：设备状态刷盘硬上限 `maxBatchSize=500`（500/s），距 1M 设备容量目标 16667 QPS 存 **≈33× 缺口**；单消费线程 | `performance-expert` B2/B3；[DeviceStatusBufferService.java#L44](file:///Users/aiden/Projects/AIOT-java/aiot-device-service/src/main/java/com/aiot/device/service/impl/DeviceStatusBufferService.java#L44) | 分批扩容 + 消费并发 + provision 化全链路压测验证 | 万级设备 / SaaS |

### P1（高优 · 随版本闭环）

- **安全辅助**：H3 配网 token 入日志（[ProvisionServiceImpl.java#L100-L104](file:///Users/aiden/Projects/AIOT-java/aiot-device-service/src/main/java/com/aiot/device/service/impl/ProvisionServiceImpl.java#L100)）；H4 `compose.base.yml#L226` 默认手机号；H5 `01-create-databases.sh#L9-L11` DB 用 root 口令 + 全权；M1 `ProductController` 只读 list/get 无角色。
- **一致性 P1**：`MeteringServiceImpl.java#L35-L49` 非原子 RMW。
- **测试 P1**：`DeviceCommandTimeoutScheduler` / `HomeDeleteCompensationTaskServiceImpl` / `LoginView` 0 测试；8 个前端视图 0 测试；2 处 Flaky（起真实 HttpServer）。
- **边界 P1**：R-A `aiot-common` 上帝模块（8/8 服务依赖 + 域 DTO 反向下沉）；R-D Nacos standalone 无鉴权；R-E prod 单节点（HA 门禁靠 `single-node-annotated` 豁免）；R-G 自研进程内熔断。
- **性能 P1**：Hikari 池不对称（device=8/home=8 vs auth=64）；JVM 堆 256m；阻塞调用在 `ForkJoinPool.commonPool`。
- **合规 P1**：G-06~G-11（保留策略 / PII 最小化 / 弱哈希 / 日志脱敏 / AI 透明 Art.50）。

### P2（记录 · 进 backlog）

- 结构债 `struct_debt=8`（须单调↓）；`catch(Exception/Throwable)` 散布 52 文件；`@Autowired` 字段注入 28 文件。
- 产品逻辑（`AIOT_PRODUCT_LOGIC_ACCEPTANCE_AND_REMEDIATION.md`）：运维域（告警/工单/审计）仅 Redis（BO-P0-1）、全库无审计列 `create_by/update_by`（BO-P0-2）。
- 数据面空壳：房间/网关/固件覆盖率 0%、Redis Stream 积压 100001 条。

---

## 六、复盘结论

- **做得好的**：① 机械门禁体系「机器可判定」成立（28/29 绿，能力/用户任务双闭环 `NO DRIFT`），验收可秒级复跑；② 多 Agent 并行把「产品验收」从单线程人工评审压成**并行取证 + 主 Agent 综合裁决**，效率与证据密度双升；③ 能力闭环 SSOT（`must_have 4/4`）使「声明 vs 事实」可机检。
- **待改进的**：① 唯一红灯 `check_ci_health` 使「产品就绪自证」失败（**宣言与事实背离**）；② 授权维度（`@RequirePlatformRole`）未覆盖全部管理面端点（**鉴权 ≠ 授权**）；③ 命令状态机缺 DB 级约束，一致性靠应用层自觉；④ HA 门禁被 `single-node-annotated` 豁免——**门禁可被注解绕过**是治理风险；⑤ 出海合规与万级容量为「未承诺即未验证」的真实缺口。
- **下个版本动作（放行前）**：闭环 **P0-A~P0-C**（越权注解 + CI 修复 + 状态机约束）→ 复跑 29 门禁转 29/29 绿 → 单客户私有化放行；出海/SaaS 须另闭环 **P0-D/P0-E** 并重新验收。

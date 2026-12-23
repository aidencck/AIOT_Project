# AGENTS.md — AIOT Cloud 项目 AI 协作统一入口

```bash
./aiotctl doctor            # G0 环境自检：issue=0 才继续
./aiotctl build all         # G1 构建：jar + image 产出
./aiotctl test <suite>      # G2 测试：communication|e2e|webhook|mqtt|shadow
```

> 跨工具根入口（AGENTS.md 开放标准，Codex / Cursor / Copilot / Gemini / Jules / Aider 原生读）。**指令优先级**：系统/用户规则 > 最近 AGENTS.md > 本文件 > 被链文档；其它工具专属文件（如 `CLAUDE.md`）仅作指针镜像，禁复制成第二事实源。**首读顺序（60 秒）**：本段命令 → §1 事实 → §2 优先级 → §4 红线（正文见 `.cursorrules`，唯一执行口径）；治理体系见 `.trae/`。
> 硬门禁：本文件 ≤ 200 行 + 首 10 行含上述 3 条命令 + 含 `.cursorrules` 指针且红线 5 域一致（由 `scripts/check_vibe_gates.sh` 校验，阈值 SSOT = `.trae/governance/gates.json`）。

## 0. 治理三视图（系统论 / 控制论 / 信息论投影）

> 定位：本节是**投影视图，不新增规则**——每行必须指向一处既有机械锚点（无锚点的叙事不入册，呼应 GATE-FIRST「门禁先行」）。三视图共用主线：**把治理从「人读散文」压成「机器可判定的闭环」**，每行给「机制 + 锚点 + 失效判据」，无判据即视为假门禁。

### 0.1 控制论视图（闭环控制：传感器 → 比较器 → 执行器）

| 控制构件 | 项目机制 | 机械锚点（阈值 SSOT = `gates.json`） | 失效判据（否证动作） |
|---|---|---|---|
| 设定值 setpoint | 阈值 / 词表 / 域清单 / 边界 glob 唯一来源 | `.trae/governance/gates.json` | 脚本内硬编码阈值 → `check_gate_first.sh` rc=1 |
| 传感器 sensor | 状态向量（风险 / 里程碑 / git / CI / 债务） | `gen_status_snapshot.sh` | 快照缺字段或不可重生成 → `check_vibe_gates.sh` rc=1 |
| 采样节律 | 控制环周期 = `snapshot.freshness_hours`（24h） | `check_vibe_gates.sh --require-fresh` | `age > 阈值` → L0 拒入 L1（止损优先） |
| 比较器 comparator | 阈值 vs 实测求偏差（副本↔SSOT 逐维对照） | `check_code_doc_drift.sh` D1–D5 | 任一维偏差 > 0 → rc=1 |
| 执行器 actuator | pre-commit / CI 阻断 + 单服务回滚 | `.githooks/pre-commit` + `ci-cd.yml` | 门禁未接线 → `check_vibe_l5.sh` P9 FAIL |
| 控制器 controller | 编排脑 L0→L4 状态机 | `.trae/agents/vibe-ops-master.md` | 缺层 → P2 FAIL（未达 L5） |
| 稳定性 stability | 负反馈阻断偏差（否证驱动，防空壳） | `check_gate_selftest.sh` | 无 `negative_test` 的维度 → 不计入治理分子 |

**不变式 C1**：负反馈环必须**闭合且接线**（未接线 = 开环 = 纸面门禁）；**采样先于决策**，样本过期即链失效。

### 0.2 信息论视图（信源 / 编码 / 校验位 / 噪声）

| 信息量 | 项目机制 | 机械锚点 | 失效判据（否证动作） |
|---|---|---|---|
| 信源 SSOT | `services.json` / `gates.json` / `.cursorrules` / `known-risks.md` | `check_code_doc_drift.sh` | 副本 ≠ SSOT → D 维 rc=1 |
| 编码 encoding | 阈值落 JSON + 生成器派生（端侧禁手改） | `gen_topology.py --check` | 手改端口 / 拓扑 → rc=1 |
| 校验位 parity | 副本↔SSOT 逐维校验（D2 服务表 / D3 成熟度 / D4 职责 / D5 规则镜像） | `check_code_doc_drift.sh` | 漂移度 > 0 → rc=1 |
| 信道噪声 | 模糊词（「趋势 / 大概 / 酌情 / 视情况」）使判据不可判定 | `vibe_ssot.fuzzy_scan` | `fuzzy_hits > 0` → rc=1 |
| 信噪比 SNR | 机检占比（`anchor=code` 权重 1.0、`human` 权重 0.5） | `governance_depth_ratio` | 下降 → `vibe_metrics.sh --assert` rc=1 |
| 熵增源 | 规则多副本但无校验 | `rule_mirror`（D5 锚点同现） | 副本删改红线锚点 → rc=1 |

**不变式 I1**：同一口径只允许**一个信源**，其余为**带校验位的投影**；冗余不带校验 = 冗余即熵，必被 D 维门禁检出。

### 0.3 系统论视图（边界 / 杠杆 / 存量-流量 / 回路）

| 系统量 | 项目机制 | 机械锚点 | 失效判据（否证动作） |
|---|---|---|---|
| 杠杆点 leverage | SSOT 下沉（改一处动全局，优先级最高） | `gates.json` 唯一来源 | 出现第二口径 → 漂移维 rc=1 |
| 存量 stock | 结构债 `struct_debt`（须单调↓） | `vibe_metrics.sh --assert` | 上升 → rc=1 |
| 必需多样性 requisite variety | 9 维责任矩阵（安全 / 一致性 / 测试 / 边界 / 可剥离 / Schema / 性能 / 文档 / 产品） | `PERF_INDICATORS.md` 指标 4 / 5 | 寄居维度 > 0 → 硬门禁 |
| 正反馈回路 R | L4 自我加强（沉淀回写 → 治理更严） | `governance_landing_ratio` 单调↑ | 下降 → rc=1 |
| 边界解耦 | 可剥离（接口隔离 / 依赖倒置 / 单服务单 PR） | `system-boundary-analyzer` 第七维 | 未评估的同步跨服务调用 → 拒入队列 |

**不变式 S1**：**先收窄边界再谈自治**——并行任务 > 1 时必用独立 `git worktree`（§7），否则耦合写即系统失稳；治理只治「SSOT 与责任单元」两个杠杆点，不治表象。

### 0.4 三视图收敛 + 角色视角（产品 / 技术 / 架构共享同一门禁闭环）

- **定方向**（系统论）：定边界与杠杆 → 只改 SSOT 与责任单元。**建机制**（控制论）：每阈值须「传感器 + 比较器 + 执行器 + 失效判据」四件套。**卡结果**（信息论）：口径单源可校验，模糊噪声归零。**共用验收** = `check_vibe_gates.sh` + `check_vibe_l5.sh` + `vibe_metrics.sh --assert` 三条全绿。
- **产品总监**：能力/用户任务/用户旅程闭环与商业计量 → 首读 `.agents/product-strategy.md`·`capability-register.json`·`user-task-register.json`·`user-journey-register.json` → 判据 `check_capability_closure.sh`·`check_user_task_closure.sh`·`check_user_journey_closure.sh`（closed⟺声明∧证据∧入口）。
- **技术总监**：交付门禁/发布回滚/可观测与成本 → 首读 §6 Gate 表·`check_vibe_l5.sh`·`vibe_metrics.sh` → 判据 G0–G7 全绿 + `vibe_metrics --assert` 防劣化。
- **架构师**：边界可剥离/分层/契约/ADR → 首读 `services.json`·`edge/contracts/*.schema.json`·`docs/adr/*` → 判据 `check_layering.sh`·`check_spec_review_gate.sh`·`check_adr_gate.sh`。

## 1. 项目事实（30 秒）

- 形态：Maven 多模块微服务（8 服务），网关 8080 起；端口 SSOT = `scripts/lib/services.json`。
- 主链路：Edge-Agent → Rule-Engine → Cloud AI(Ollama) → Feedback → 案例库。
- 中间件：MySQL / Redis Streams / EMQX / Nacos。
- 量产面：Gateway + Auth + Device + Home；Rule/Shadow/MQTT-Adapter/Data-Parser 为可运行待产品化。

## 2. 规则优先级（冲突时按序）

`安全红线(P0/P1) > 架构分层 > 接口契约 > 性能与可观测 > 代码风格`

- 唯一执行口径：`.cursorrules`
- 深度规范：`docs/development_standards.md`、`docs/AI_DEVELOPMENT_VERIFICATION.md`

## 3. 开发流程（RDV：需求验证驱动）

1. 先确认 AC（`docs/sprints/*`）；无 AC 先补模板。**产品能力任务**须先对齐 `.trae/governance/capability-register.json`（capability id + 任务号），完成即同步注册表/项目状态/能力矩阵。
2. 先测后码：先写 JUnit5 + Mockito 骨架（成功/失败/边界/越权/并发），允许初始失败。
3. 实现至测试全绿；核心方法注释标 `// Implements [AC-ID]`。
4. DoD：单测全绿 + AC 清单勾选完成。**诚实门禁**：未实测不得声称「已通过」；未验证项标注 `NOT VERIFIED` 并附复现命令（给 Agent 诚实出口，防「我跑了」式幻觉）。

## 4. 必守红线（指针，正文见 `.cursorrules`）

- **安全**：DELETE/UPDATE 涉 `resourceId + homeId(tenantId)` 必二次校验归属；`/api/**` 默认鉴权；密钥只来自环境变量。
- **数据**：DDL/索引/约束**只走** `aiot-db-migrator` 的 Flyway；禁止直改生产库。
- **AI**：诊断结果**必过** `AiSchemaValidator` 归一化。
- **通信**：跨服务内部接口 `/api/v1/internal/**` + `X-Internal-Token`；关键链路用 Redis Stream + ACK，禁 Pub/Sub。
- **发布**：单服务灰度 + 自动回滚；禁 `docker compose up -d` 全量覆盖生产。

## 5. 治理资产根图（L4 治理 / L1 策略 / L2 执行 / L3 工具）

> 根 = 基线四子系统（`check_trae_baseline.sh` 四接触点，TOTAL=64/64）。**每个资产必须绑定「守护门禁 + 度量字段 + 失效判据」三件套**；只挂存在性、无机械守护的仅算素材（如 `.trae/documents/`），不入治理根（对齐 §0 与 GATE-FIRST）。

### 5.1 根 L4 · 治理层（SSOT / 规则 / 门禁 / 知识）

| 资产 | 定位 | 守护门禁（机械锚点） | 度量字段 | 锚点 |
|---|---|---|---|---|
| `.trae/governance/gates.json` | 阈值/词表/域/边界 glob 唯一 SSOT | `check_vibe_gates.sh` + `check_gate_first.sh`（机器形态即声明） | `fuzzy_hits` / `root_rule_domains` | code |
| `.cursorrules` | 红线唯一执行口径 | `check_vibe_gates.sh` 5 域双向一致 + `check_code_doc_drift.sh` D5 | `root_rule_domains` | human（副本 code 校验） |
| `AGENTS.md` | 跨工具根入口（本文件） | `check_vibe_gates.sh` ROOT_RULE_GATE | `root_rule_lines` | code |
| `.trae/knowledge/architecture-map.md` | 架构地图（服务表/成熟度/职责投影） | `check_code_doc_drift.sh` D2/D3/D4 | 漂移维数=0 | human |
| `.trae/knowledge/known-risks.md` | 风险/教训 SSOT | `check_risk_register.sh` | `risk_register_consistency` | human（NOT code-truth） |
| `.trae/checklists/*.md` | 门禁清单（性能/发布回滚/Skill 范围/MCP/门禁先行/元审计） | `check_vibe_gates.sh` fuzzy + `check_gate_first.sh` | `fuzzy_hits` / `gate_first_coverage` | human |
| `.trae/templates/*.md` | 任务卡/Agent/Skill/复盘模板 | `check_trae_baseline.sh`（存在）+ `check_gate_first.sh` | `gate_first_coverage` | human |
| `.trae/status_snapshot.json` | L0 感知状态向量 | `check_vibe_gates.sh`（`--require-fresh` 卡 age） | `snapshot_age_h` | code（生成器派生） |
| `.trae/eval/vibe_metrics_series.jsonl` | 度量时序（防劣化基线） | `vibe_metrics.sh --assert` | `gate_pass_rate` / `governance_landing_ratio` | code |
| `docs/adr/*.md` | 边界裁决留痕 | `check_adr_gate.sh` | `adr_coverage` | code |
| `.trae/reports/spec-review-*.md` | 边界变更 AC 对齐报告 | `check_spec_review_gate.sh` | `SPEC_REVIEW_COVER=100%` | code |
| `.trae/sources/INDEX.md` · `.trae/documents/*.md` | 资产索引 / 规划素材 | `check_trae_baseline.sh`（仅存在性） | — | human（素材，不入根） |

### 5.2 根 L1 · 策略层（项目 Skill · 10 个，白名单=SSOT）

| 资产 | 定位 | 守护门禁 | 度量字段 |
|---|---|---|---|
| `aiot-remote-dev` · `aiot-github-ops` | 运维（G0–G7）/ GitHub 连接器统一入口（MCP/gh CLI 通道） | `check_trae_baseline.sh`（白名单 + remote-dev 副本 `diff=0`）+ `check_gate_first.sh` | 口径漂移度=0 / `gate_first_coverage` |
| `aiot-security-audit` · `aiot-consistency` · `aiot-schema-validator` | 只读分析（安全 / 幂等 / schema 契约） | `check_vibe_gates.sh` fuzzy（SKILL.md 入扫描）+ `check_gate_first.sh` | `fuzzy_hits` / `gate_first_coverage` |
| `aiot-test-coverage` · `aiot-system-boundary` | 只读分析（测试缺口 / 边界可剥离） | 同上 | 同上 |
| `product-agent` · `product-prototype` · `project-doc-agent` | 产品 / 原型 / 文档产出 | 同上 | 同上 |

### 5.3 根 L2 · 执行层（项目 Agent · 8 个）

| 资产 | 定位 | 守护门禁 | 度量字段 |
|---|---|---|---|
| `vibe-ops-master` | 编排脑（L0→L4，唯一可写编排者） | `check_agent_spec.sh`（frontmatter/tools/注册表）+ `check_vibe_l5.sh` P1/P2/P3 | `agent_spec_coverage` |
| `consistency-analyzer` · `schema-validator` · `security-auditor` · `spec-reviewer` · `system-boundary-analyzer` · `test-coverage-analyzer` | 只读分析（6 个，读写分离红线） | `check_agent_spec.sh`：`tools ⊆ read_only_tools`（无写/执行工具） | `agent_spec_coverage` |
| `prototype-designer` | 原型产出（非只读） | `check_agent_spec.sh` frontmatter + 注册表 + baseline（契约 / cite） | `agent_spec_coverage` |

### 5.4 根 L3 · 工具层（必选 MCP · 3 个）与跨根锚点

| 资产 | 定位 | 守护门禁 | 度量字段 |
|---|---|---|---|
| `mcp_Memory` · `mcp_Sequential_Thinking` · `mcp_GitHub` | 记忆 / 顺序思考 / 仓库协作 | `check_trae_baseline.sh` L3：场景目录 + `SERVER_METADATA.json` + `tools/*.json` | 四子系统 64/64 |
| `scripts/check_*.sh`（29 门禁/巡检） | 机械锚点本体（比较器 / 执行器） | `check_gate_selftest.sh`（否证实跑）+ `check_gate_first.sh` | 否证 13/13 |
| `scripts/gen_*.sh` · `gen_topology.py` · `gen_api_manifest.py` · `perf/assert_perf_gate.py` | SSOT 生成器 + 断言本体（拓扑 / 快照 / API manifest / 性能判据） | `gen_topology.py --check` · `gen_api_manifest.py --check` + 快照可重生成 + G7 性能 `status=passed` | — |
| `check_vibe_l5.sh` · `vibe_metrics.sh` | 顶层裁决（L5 判据 / 防劣化） | 自跑常绿 + CI 接线（`check_vibe_l5.sh` P9） | `governance_landing_ratio` |
| `edge/contracts/*.schema.json` | 事件/DTO 契约（边界类） | `schema-validator` + `check_spec_review_gate.sh`（边界 glob） | `SPEC_REVIEW_COVER` |

### 5.5 根图不变式

- **R1 覆盖**：L4/L1/L2/L3 每类资产至少一处机械守护；新增资产须在 `check_trae_baseline.sh` 白名单登记，否则基线不计入。
- **R2 去单点**：守护门禁本身受 `check_gate_selftest.sh` 否证（防空壳）；无否证动作的门禁不计入 `governance_landing_ratio` 分子。
- **R3 锚点诚实**：`anchor: human` 资产（`.cursorrules` / `known-risks.md` / 各 `.md`）须经生成器或副本对照向 code 收敛；未收敛前在 `gates.json` 显式标 `anchor`。

## 6. 可观测与门禁（闭环第 4 环：卡结果）

> 控制论视角：Gate=比较器，`gate_summary` 摘要=状态反馈，可观测栈=传感器；每 Gate 须「命令可跑 + 判据可机读 + 证据落盘」方入闭环。

| Gate | 动作 | 入口命令 | 通过判据（机读） |
|---|---|---|---|
| G0 自检 | 命令/密钥/端口/compose 语法 | `./aiotctl doctor` | `DOCTOR PASSED (0 issues)` |
| G1 构建 | jar + image | `./aiotctl build all` | `mvn` 0 失败 + 镜像产出 |
| G2 测试 | 5 套件 | `./aiotctl test communication\|e2e\|webhook\|mqtt\|shadow` | 套件全绿 |
| G3 迁移 | Flyway validate + migrate | `./aiotctl migrate --db all` | validate 0 失败 |
| G4 发布门禁 | 健康 + 连接 + JWT | `./aiotctl gate <env> <svc>` | `emit G4 status=passed` |
| G5 灰度 | 单服务灰度 + 自动回滚 | `./aiotctl canary <env> <svc> <tag>` | 灰度窗口健康持续通过 |
| G6 验证 | 运行时冒烟 + 发布后健康 | `./aiotctl verify-app` / `release-health <svc>` | `emit G6 status=passed` |
| G7 观测 | 可观测栈 + 性能门禁 | `./aiotctl observability verify` + `assert_perf_gate.py <report> <profile>` | 端点 200 + JSON `status=passed` |

- **唯一判据**：部署=`./aiotctl verify <env>`（TCP 全端口就绪 + 健康，不看"看起来起来了"）；性能=`scripts/perf/assert_perf_gate.py` 输出 JSON `status=passed`，阈值硬编码于脚本：`ci-smoke` success≥0.995 / 5xx=0 / p95≤0.200s / p99≤0.400s，`nightly-baseline` success≥0.999 / 5xx 比≤0.001 / p95≤0.300s / p99≤0.800s。
- **证据落盘（L4 度量输入）**：每个发布/回滚/健康门禁经 `gate_summary::emit` 落 `scripts/.release_state/gates/*.json` 并追加 `timeline.jsonl`，schema `{gate,status,service,metrics,elapsed_sec,ts,trace_id}`；`./aiotctl vibe-metrics --assert` 聚合该序列，**pass_rate 劣化即非 0 退出**。
- **可观测三支柱**：Metrics=Micrometer/Prometheus（AI SLI 埋点 `aiot.ai.llm.*` / `aiot.stream.*` / `aiot.ai.persistence.*`，告警经 `ops-router`→Alertmanager）；Logs=`./aiotctl log-query --trace-id/--service/--level`（Loki 优先，降级 docker logs）；Traces=traceId 贯穿（`MdcTaskDecorator` 透传，禁裸异步）+ Tempo；容器层 `docker-ops events|watermark`，JVM `jvm-diagnostics`。
- **演练即自证**：`./aiotctl drill rollback|canary|inject-fault|load-verify` 验证闭环本身可用（发布后与回滚恢复后各跑一次负载/正确性冒烟）。

## 7. 并行与隔离

- 多任务并行时**每个任务用独立 `git worktree` checkout**，禁止共享工作区，防编辑互相覆盖。

## 8. 变更影响清单（改这里必查那里）

| 改这里 | 必查这里 |
|---|---|
| 服务职责 | `scripts/lib/services.json`（AIOT-GEN 生成 → architecture-map §1 + README 状态列，禁手改） |
| 路由 | Gateway `application.yml` + 前端 `api/*.ts` + 契约测试 |
| DB 表 | `aiot-db-migrator` Flyway + 实体/Repository + 契约 |
| 事件/DTO | `edge/contracts/*.schema.json` + 全部消费者 + 契约套件 |
| 端口 | `scripts/lib/services.json`（AIOT-GEN 生成，禁手改） |
| 产品能力/任务勾选 | `.trae/governance/capability-register.json` + `docs/PROJECT_STATUS.md` + `docs/wiki/capability-matrix.md`（`check_capability_closure.sh` 判漂移） |
| 用户任务 | `.trae/governance/user-task-register.json`（`check_user_task_closure.sh` 判漂移：entry 可达 ∧ evidence 可达 ∧ must_have 能力锚定 ∧ 非内部端点全覆盖） |
| 用户旅程 | `.trae/governance/user-journey-register.json`（`check_user_journey_closure.sh` 判漂移：阶段任务/能力引用可达 ∧ 阶段级验收可度量 ∧ 非 frozen 任务全覆盖 ∧ 阶段状态自洽） |

## 9. 治理门禁自检

> 全量确定性门禁 = `scripts/check_*.sh` 共 29 个；下为编排必跑集（按域分组，组内以 `;` 串联、各自独立执行），其余按变更域触发（见 `.trae/checklists/GATE_FIRST.md`）。

```bash
bash scripts/check_trae_baseline.sh; bash scripts/check_vibe_gates.sh; bash scripts/check_vibe_gates.sh --require-fresh   # 基线/根规则/模糊/快照
bash scripts/check_gate_first.sh; bash scripts/check_spec_review_gate.sh; bash scripts/check_adr_gate.sh                  # 治理/边界三件套
bash scripts/check_code_doc_drift.sh; bash scripts/check_api_doc_drift.sh; bash scripts/check_api_route_coverage.sh; bash scripts/check_error_code_doc.sh   # 代码↔文档漂移
bash scripts/check_capability_closure.sh; bash scripts/check_user_task_closure.sh; bash scripts/check_risk_register.sh; bash scripts/check_findings_triage.sh   # 闭环（能力/用户任务/风险/发现）
bash scripts/check_agent_spec.sh; bash scripts/check_frontend_gate.sh; bash scripts/check_key_semantics.sh; bash scripts/check_gate_selftest.sh   # Agent 规格/前端/键语义/元门禁否证
bash scripts/check_host_harness.sh; bash scripts/check_layering.sh; bash scripts/check_memory_health.sh; bash scripts/check_vibe_l5.sh   # 宿主 Harness/分层/记忆/L5 裁决
bash scripts/check_ci_health.sh; bash scripts/check_memory_budget.sh; bash scripts/check_alert_delivery.sh; bash scripts/check_tenant_coverage.sh; bash scripts/check_ha_readiness.sh   # 产品就绪（PRD §7：CI/预算/触达/租户/HA）
```

## 10. 安全约束

- 密钥/密码不落仓库；默认值缺失即 fail-fast。
- 写操作（deploy / rollback / migrate / 改知识库状态列）先 `NotifyUser` 审批。

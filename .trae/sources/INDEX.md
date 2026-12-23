# Trae Sources Index

## 目标

- 提供 Skill/Agent/MCP 的一站式来源索引，避免来回查找。
- 以“本机实测路径优先，外部文档次之”为原则。

## 本机来源（优先级 P0）

| 类型 | 路径 | 用途 | 维护人 |
|---|---|---|---|
| Skill 安装目录 | `~/.trae/skills/` | 查看已安装 Skill 定义（`SKILL.md`） | TL/平台 |
| 项目远程运维 Skill | `.trae/skills/aiot-remote-dev/SKILL.md`（仓库版，**SSOT**）；`~/.trae/skills/aiot-remote-dev/SKILL.md`（本机版，同步副本） | SSH 直连 `/opt/aiot-cloud` 的巡检/发布/回滚/日志 | TL/平台 |
| Skill 开关配置 | `~/.trae/skill-config.json` | 管理禁用 Skill | TL/平台 |
| MCP 注册目录 | `~/.trae/mcps/` | 查看场景下可用 MCP 与工具清单 | TL/平台 |
| MCP 元信息 | `~/.trae/mcps/<scene>/solo_agent/<mcp>/SERVER_METADATA.json` | 校验服务名与可用性 | TL/平台 |
| MCP 工具清单 | `~/.trae/mcps/<scene>/solo_agent/<mcp>/tools/*.json` | 校验具体工具能力 | TL/平台 |

## 项目来源（优先级 P1）

| 类型 | 路径 | 用途 | 更新触发 |
|---|---|---|---|
| 操作总文档 | `docs/TRAE_AGENT_SKILL_应用指南_聊天记录.md` | 使用规范与流程 | 流程变更 |
| 任务证据 | `docs/tasks/` | Agent 执行分工与留痕 | 任务完成 |
| 运行手册 | `docs/runbooks/` | 发布/回滚/演练步骤 | 演练后 |
| MCP 基线清单 | `.trae/checklists/MCP_BASELINE.md` | 场景必选 MCP 约束（已与实际可用对齐） | 每周巡检 |
| Skill 白名单清单 | `.trae/checklists/SKILL_SCOPE.md` | 项目 Skill 白名单/禁用治理 | Skill 增删 |
| 发布回滚闭环清单 | `.trae/checklists/RELEASE_ROLLBACK_LOOP.md` | 5 阶段闭环门禁与判据 | 发布/演练变更 |
| 绩效指标清单 | `.trae/checklists/PERF_INDICATORS.md` | Agent/Skill 三层 12 指标评估 | 指标口径变更 |
| Agent 任务卡模板 | `.trae/templates/AGENT_TASK_CARD.md` | 统一输入输出格式 | 模板升级 |
| 复盘模板 | `.trae/templates/RETROSPECTIVE_TEMPLATE.md` | 任务/事故/演练复盘沉淀 | 复盘 |
| Agent 定义模板 | `.trae/templates/AGENT_TEMPLATE.md` | 新增 Agent 定义规范（frontmatter / 契约 / 工具授权边界） | 模板升级 |
| Agent 规格门禁脚本 | `scripts/check_agent_spec.sh` | Agent frontmatter 契约 + tools 角色边界 + 注册表一致性（CI job `trae-memory-baseline`） | Agent 定义/工具边界口径变更 |
| 链路地图 | `.trae/knowledge/architecture-map.md` | 8 服务+中间件+AI 诊断链路（§1 服务表为 AIOT-GEN 生成区） | 架构变更 |
| 已知风险库 | `.trae/knowledge/known-risks.md` | P0/P1 风险与教训沉淀 | 复盘/事故 |
| 基线巡检脚本 | `scripts/check_trae_baseline.sh` | 四子系统基线自动核对 | 每周巡检/CI |
| 治理门禁脚本 | `scripts/check_vibe_gates.sh` | 根规则长度 + 快照新鲜度 + 模糊门禁（pre-commit/CI 阻断） | 门禁口径变更 |
| 进度快照脚本 | `scripts/gen_status_snapshot.sh` | 生成 `.trae/status_snapshot.json` 供编排 Agent 感知进度 | 每轮编排启动前 |
| 代码↔文档漂移门禁 | `scripts/check_code_doc_drift.sh` | 代码事实(services.json) vs 文档(架构地图/README)漂移=0（端口/服务表/成熟度/职责/规则副本，D1–D5；CI job `doc-code-drift-guard`） | 端口/服务表/成熟度/职责/规则副本口径变更 |
| 拓扑生成器（真理层收敛） | `scripts/gen_topology.py` | 从 `services.json`(SSOT) 派生端口副本 + `architecture-map §1`(服务/端口/职责/成熟度) + `README 项目状态`（AIOT-GEN 生成区，禁手改）；`--check` 手改即 RC=1 | 服务清单/端口/职责/成熟度变更 |
| 风险库一致性门禁 | `scripts/check_risk_register.sh` | known-risks.md 状态列受控词表 + struct_debt 与 status_snapshot.json 一致（CI job `doc-code-drift-guard`） | 风险状态词表/结构债口径变更 |
| 元门禁（有效性哨兵） | `scripts/check_gate_selftest.sh` | 对声明 `runnable` 的治理维度实跑否证动作（注入故障→断言门禁 RC=1→还原），防空壳门禁刷分（CI job `doc-code-drift-guard`） | 维度 runnable/anchor/negative_test 变更 |
| 元审计清单 | `.trae/checklists/META_AUDIT.md` | 元认知+元逻辑三纪律（否证优先/名实一致/锚点诚实）与 F1–F5 修正 | 元审计纪律变更 |
| 门禁先行清单 | `.trae/checklists/GATE_FIRST.md` | 治理变更三件套（谓词+门禁脚本+度量字段）纪律 | 治理流程变更 |
| 门禁先行门禁脚本 | `scripts/check_gate_first.sh` | 治理类变更缺三件套即阻断（CI job `governance-gate-first`） | 治理 glob/声明块语法变更 |
| ADR 留痕门禁脚本 | `scripts/check_adr_gate.sh` | 边界类变更必须有 `docs/adr/` ADR（CI job `governance-gate-first`） | ADR 口径变更 |
| ADR 目录与模板 | `docs/adr/0000-template.md` | 跨服务边界决策留痕模板（W0.3） | 模板升级 |
| 运维 Skill（版本化） | `.trae/skills/aiot-remote-dev/SKILL.md` | G0–G7 运维门禁 | Gate 变更 |
| 安全审计 Skill | `.trae/skills/aiot-security-audit/SKILL.md` | 只读安全审计门禁 | 安全策略变更 |
| 一致性/幂等 Skill | `.trae/skills/aiot-consistency/SKILL.md` | 数据链路一致性/幂等分析 | 幂等/一致性策略变更 |
| Schema 校验 Skill | `.trae/skills/aiot-schema-validator/SKILL.md` | AI 诊断 schema/枚举校验 | 契约变更 |
| 测试覆盖 Skill | `.trae/skills/aiot-test-coverage/SKILL.md` | 测试覆盖缺口分析 | 测试策略变更 |
| 系统边界 Skill | `.trae/skills/aiot-system-boundary/SKILL.md` | 系统边界/依赖七维分析 | 架构变更 |
| 产品 Agent Skill | `.trae/skills/product-agent/SKILL.md` | 需求→PRD→闭环矩阵 | 需求方法论变更 |
| 产品原型 Skill | `.trae/skills/product-prototype/SKILL.md` | 需求→线框/高保真/可交互原型→分享链接 | 原型方法论变更 |
| 项目文档 Agent Skill | `.trae/skills/project-doc-agent/SKILL.md` | 文档分层(L0–L4)/工程规范/Wiki 同步 | 文档体系变更 |
| GitHub 连接器 Skill | `.trae/skills/aiot-github-ops/SKILL.md` | GitHub 能力全景 + MCP/gh CLI 通道划分 + G1–G4 缺口补位 | GitHub 能力/通道变更 |
| 文档总纲（分层+目录契约） | `docs/README.md` | 文档分层模型 / 目录契约 / DocQA 五维评分卡 / 五档补齐 | 文档结构变更 |
| 能力登记册（已落地） | `docs/wiki/capability-matrix.md` | 已落地（current）能力唯一登记 | 能力落地 |
| 未落地能力登记册（单一入口） | `docs/wiki/planned-capabilities-register.md` | `planned`/`in-progress`/`superseded` 规划稿唯一登记 | 新增/落地规划稿 |
| 治理任务台账（唯一入口） | `.trae/documents/aiot-ai-coding-wbs.md` | 治理任务**合并验收台账**（W0–W9 批次 + D1–D8 结构缺口 + OP/T 子清单收敛；§6 验收总表 / §8 变更记录） | 治理任务/门禁变更 |
| 治理子清单（已收敛留痕） | `.trae/documents/aiot-vibe-best-practices-tasklist.md`、`.trae/documents/aiot-agent-spec-remediation-tasklist.md` | OP-1~OP-11 / T1~T8 **变更留痕**（结论已并入 WBS §6/§8，不再独立维护状态） | 子清单变更 |
| Vibe Coding 业界研究（归档素材） | `.trae/documents/aiot-vibecoding-state-of-art-2026.md` | 2026 Vibe Coding 现状/最佳实践调研（归档，非治理根） | 调研更新 |
| Trae 落地判定评估（归档素材） | `.trae/documents/aiot-trae-vibe-landability-assessment.md` | SOTA 报告拆解 + Trae 落地判定 + 改造清单 H-1~H-6（归档，非治理根） | 评估口径变更 |
| 宿主 Harness 审计门禁 | `scripts/check_host_harness.sh` | 审 Trae 宿主 `~/.trae/permission/global.json` 的 lethal trifecta / 危险命令白名单 / mcpRules 默认策略（HF1–HF3；阈值 SSOT=`gates.json → host_harness`，`--ci` 无 `~/.trae` 时跳过） | 宿主配置口径变更 |

## 外部来源（优先级 P2）

- Trae-Ralph 配置说明：
  - [CONFIGURATION.md](https://github.com/ylubi/Trae-Ralph/blob/main/docs/CONFIGURATION.md)
- Trae-Ralph 文档导航：
  - [README.md](https://github.com/ylubi/Trae-Ralph/blob/main/docs/README.md)

## 使用规则

1. 先查 P0（本机实际可用），再查 P1（项目规范），最后查 P2（外部资料）。
2. 任何“新增/禁用 Skill”都要同步记录到本索引和周报。
3. 任何“场景 MCP 能力变化”都要同步更新 `MCP_BASELINE.md`。
4. 双份维护的 Skill（如 `aiot-remote-dev`）以**仓库版**为单一事实源，本机版为同步副本；改动先改仓库版，再同步本机版。

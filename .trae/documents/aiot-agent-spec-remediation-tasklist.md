---
status: active
owner: 产研负责人 / TL
fact_source: .trae/agents 全维度合规审查（2026-12-22）+ 8 门禁实测回归
updated_at: 2026-12-22
depends_on:
  - .trae/governance/gates.json
  - .trae/agents/vibe-ops-master.md
  - scripts/check_agent_spec.sh
---

# Agent 定义规格治理任务清单（T1 ~ T8）

> 定位：把「.trae/agents 全维度合规审查」发现的根因固化为**可执行、可门禁、可回滚**的任务清单，逐项落地并机械核验。
> 口径：每条含「目标 / 动作 / 交付物 / 硬门禁(DoD) / owner / 状态 / 回滚」。**禁止只描述不卡结果。**
> 北极星：`agent_spec_coverage = 1.0` 且 `gate_first_coverage = 1.0` 且 8 项基线门禁全绿。
> **状态：已收敛（2026-12-22）** — T1~T8 **全部闭环**，验收结论已并入 `aiot-ai-coding-wbs.md` §6/§8；本文件仅保留**变更留痕**，不再独立维护状态。

## 0. 判据与基线

| 项 | 说明 |
|---|---|
| 差距来源 | `.trae/agents/*.md` 8 个 Agent 定义实测（frontmatter 契约 / tools 授权 / 注册表一致性 / 描述语言） |
| 三大根因 | ① **规格漂移**：description 英文与项目中文规范脱节、缺「触发」契约词；② **过度授权**：只读 Agent 声明空间无上界、读写未分离；③ **注册表漂移**：脚本硬编码 `REQUIRED_AGENTS` 与文件系统实际集合可能不相等 |
| 现状底座 | 8 Agent（6 只读分析 + 1 原型设计 + 1 编排脑）+ 9 Skill + G0–G7 门禁 + `gates.json` SSOT |
| 治理维度 | `governance_landing_ratio = mechanized/declared`：本轮新增 `agent_frontmatter_contract`、`agent_tools_bound` 两维。**实测值唯一来源 = `.trae/status_snapshot.json`，禁手写复述** |
| 硬门禁 SSOT | `.trae/governance/gates.json`（`agent_spec` 段 + `governance_dimensions` 段）；脚本禁止内重复硬编码白名单 |

## 1. 任务清单总表

| ID | 优先级 | 任务 | 交付物 | 硬门禁（DoD） | owner | 状态 |
|---|---|---|---|---|---|---|
| T2 | P0 | Agent 规格门禁脚本（门禁本体） | `scripts/check_agent_spec.sh` | 退出码 0；输出含度量字段 `agent_spec_coverage`；判据 A–G 齐备（frontmatter / name==stem / description 中文+触发 / tools⊆允许集 / 只读⊆只读集 / 契约+cite / 注册表双向相等）；SSOT 读 `gates.json→agent_spec` | 平台 | ✅ 已落地 |
| T3 | P0 | SSOT 注册（机器形态治根因） | `gates.json`→`agent_spec` 段 + 2 条 `governance_dimensions` | `required_agents` 8 个、`read_only_agents` 6 个、`allowed_tools` 19、`read_only_tools` 6 均登记；`agent_frontmatter_contract`/`agent_tools_bound` 均 declared+mechanized=true | 平台 | ✅ 已落地 |
| T1 | P0 | 新增 Agent 的工程化模板 | `.trae/templates/AGENT_TEMPLATE.md` | 含 GATE-FIRST 声明块（谓词/脚本/度量字段三件套）+ 工具授权模型表 + 机检 7 项清单 | TL | ✅ 已落地 |
| T5 | P0 | 8 个 Agent 定义重构 | `.trae/agents/*.md`（8 个） | 8/8 合规：6 只读 Agent 描述中文化+含「触发」；全部含契约(Output format/验收口径)+cite；追加 GATE-FIRST 块 | TL | ✅ 已落地 |
| T4 | P1 | 存量豁免反向错配修正 | `gates.json`→`gate_first.grandfathered=[]` + `.trae/checklists/PERF_INDICATORS.md` | `grandfathered` 仅登记规则引入前存量（本变更集 git 状态 A/M 不适用）；PERF_INDICATORS 补 GATE-FIRST 块使 `check_gate_first.sh` 违规=0 | TL | ✅ 已落地 |
| T7 | P1 | 门禁接线（CI / 根规则 / 索引 / 基线 / 漂移计数） | `ci-cd.yml` + `AGENTS.md` §9 + `.trae/sources/INDEX.md` + `SKILL_SCOPE.md` + `check_trae_baseline.sh` | CI `trae-memory-baseline` job 含 `check_agent_spec.sh` 步骤；AGENTS.md §9 含该命令；INDEX 登记脚本；SKILL_SCOPE 计数漂移修正（8→9 Skill / 5→6 Agent）；基线 `REQUIRED_FILES` 含模板 | 平台 | ✅ 已落地 |
| T6 | P1 | 工具授权边界决策留痕 | `docs/adr/0001-agent-runtime-capability.md` | 覆盖 `check_adr_gate.sh` 判定（含边界文件 `.trae/agents/*.md` 路径引用）；记录方案 A 采纳 / B、C 否决及证据 | TL | ✅ 已落地 |
| T8 | P0 | 全量门禁回归 + 逐任务质量核验 | 本清单 + 实测回归日志 | 8 项基线门禁全绿；逐任务 DoD 逐条核验并留证 | TL | ✅ 已落地 |

**执行批次（拓扑，禁跳批）**

| 批次 | 任务 | 出口条件 |
|---|---|---|
| Batch 0（地基） | T2 → T3 | 门禁脚本可跑 + SSOT 登记齐备（脚本无硬编码白名单） |
| Batch 1（资产） | T1 ∥ T5 | 模板可复制 + 8 Agent 全合规 |
| Batch 2（清债） | T4 ∥ T6 | 豁免表无误配 + ADR 留痕 |
| Batch 3（收口） | T7 → T8 | 门禁接线进 CI + 全量回归绿 |

## 2. 逐项任务卡

### T2 Agent 规格门禁脚本 `scripts/check_agent_spec.sh`
- **目标**：把「Agent 定义规格」从人工评审升级为**可机械触发**门禁，一次治三处根因。
- **动作**：新增脚本，SSOT 读 `.trae/governance/gates.json → agent_spec`；实现判据 A–G：A frontmatter 含 `name/description/tools`；B `name`==文件名 stem；C `description` 含中文且含「触发」；D `tools ⊆ allowed_tools`；E 只读 Agent 的 `tools ⊆ read_only_tools`；F 含契约（`Output format`/`验收口径`）+ `cite`；G 注册表双向相等（脚本 `REQUIRED_AGENTS` == 目录实际集合）。`--json` 机读；退出码 0/1/2。
- **硬门禁**：初版即**证明有效**——对未改造 Agent 报 6 个「description 缺中文触发词」，`agent_spec_coverage=0.25`。
- **回滚**：删除脚本 + 移除 CI 步骤 + 移除 `gates.json→agent_spec` 段。

### T3 SSOT 注册（机器形态）
- **目标**：消灭「脚本内硬编码白名单」，阈值/允许集单源。
- **动作**：`gates.json` 新增 `agent_spec` 段（`dir` / `required_agents`8 / `read_only_agents`6 / `read_only_tools`6 / `allowed_tools`19 / `metric_field` / `gate_script` / `ci_job`）；`governance_dimensions.dimensions[]` 追加 `agent_frontmatter_contract`、`agent_tools_bound`（均 declared+mechanized=true，带 `negative_test`）。
- **硬门禁**：脚本零硬编码白名单；机械化率可重算（值以 `.trae/status_snapshot.json` 为准）；两维度 `negative_test` 可手动复现 rc=1。
- **回滚**：`gates.json` revert。

### T1 Agent 定义模板 `.trae/templates/AGENT_TEMPLATE.md`
- **目标**：新增 Agent 有统一工程化范式，避免规格漂移复发。
- **动作**：模板本体含 frontmatter 规范 + 决策/范围/契约段 + GATE-FIRST 声明块；附录含「工具授权模型（读写分离红线）」表与「落地门禁（机检 7 项）」表。
- **硬门禁**：含三件套声明块（`check_gate_first.sh::block_valid` 通过）；`check_trae_baseline.sh` 的 `REQUIRED_FILES` 收录该模板。
- **回滚**：`git rm` 模板 + 基线列表移除。

### T5 8 个 Agent 定义重构
- **目标**：8/8 达规格门禁。
- **动作**：6 只读 Agent（consistency-analyzer / schema-validator / security-auditor / spec-reviewer / system-boundary-analyzer / test-coverage-analyzer）`description` 英文→中文且含「触发」；全部 Agent 追加 GATE-FIRST 声明块；`vibe-ops-master` 修正计数漂移（「5 Agent + 8 Skill」→「6 Agent + 9 Skill」）。
- **硬门禁**：`AGENT_SPEC status=passed, agents_compliant=8/8, agent_spec_coverage=1.0`。
- **回滚**：8 文件 `git checkout`。

### T4 存量豁免反向错配修正 + PERF_INDICATORS 补块
- **目标**：GATE-FIRST 存量豁免表只承载「规则引入前存量」，不掩盖本变更集新增。
- **动作**：`gates.json → gate_first.grandfathered` 清空为 `[]`（原 4 条与 git 状态 A/M 反向错配）；补充 `_grandfathered_comment` 明确「同变更集新增（git A）不适用豁免」；`.trae/checklists/PERF_INDICATORS.md` 补 GATE-FIRST 声明块。
- **硬门禁**：`check_gate_first.sh` 违规由 4 收敛为 0，`gate_first_coverage=1.0`。
- **回滚**：`gates.json` / 清单 revert。

### T7 门禁接线
- **目标**：门禁「纸面存在但未接线」→ 机械触发。
- **动作**：`ci-cd.yml` 在 `trae-memory-baseline` job 插入 `bash scripts/check_agent_spec.sh`；`AGENTS.md §9` 增命令（原 8→9 条）；`.trae/sources/INDEX.md` 登记模板与脚本；`SKILL_SCOPE.md` 修正计数漂移；`check_trae_baseline.sh` 的 `REQUIRED_FILES` 收录模板（11→12）。
- **硬门禁**：CI job 含步骤；`check_trae_baseline.sh` 52/52 通过；文档计数自洽。
- **回滚**：逐文件 revert。

### T6 工具授权边界决策留痕 ADR-0001
- **目标**：把「是否把 Agent `tools:` 硬收敛到运行时 8 工具白名单」的取舍留痕，满足边界类变更 ADR 门禁。
- **动作**：新建 `docs/adr/0001-agent-runtime-capability.md`；决策 A（采纳）=「声明空间上界 19 + 只读集 6 + 读写分离机检」，运行时可用性登记为开口；B（硬编码 8 工具白名单）/ C（不建门禁）否决；含证据、影响面表、回滚策略。
- **硬门禁**：`check_adr_gate.sh` 判定覆盖（ADR 文本含边界文件路径 / head_sha）。
- **回滚**：`git rm` ADR（保留取代链）。

### T8 全量门禁回归 + 逐任务质量核验
- **目标**：一次运行确证 8 项基线门禁全绿，并逐任务核验 DoD。
- **动作**：逐条执行 8 项门禁（见 §3），提取度量字段；对照 §1 逐任务 DoD 打勾。
- **硬门禁**：8/8 门禁退出码 0；度量字段达北极星值。
- **回滚**：不适用（只读验证）。

## 3. 验收总表（T8 实测回归）

> 执行：`bash scripts/check_*.sh` 逐条；base=工作区。

| # | 门禁脚本 | 退出码 | 关键度量 | 归属 |
|---|---|---|---|---|
| 1 | `check_trae_baseline.sh --ci` | 0 | BASELINE PASSED（52/52 项，0 失败） | T1/T5/T7 |
| 2 | `check_vibe_gates.sh --ci --skip-baseline` | 0 | ROOT_RULE_GATE ✓ / SNAPSHOT_FRESH age=0.0h ✓ / FUZZY_GATE_ZERO 命中=0 ✓ | T3/T7 |
| 3 | `check_agent_spec.sh` | 0 | **AGENT_SPEC PASS · agents_compliant=8/8 · agent_spec_coverage=1.0** | T2/T3/T5 |
| 4 | `check_gate_first.sh` | 0 | **GATE_FIRST PASS · violations=[] · gate_first_coverage=1.0** | T1/T4/T5 |
| 5 | `check_adr_gate.sh` | 0 | ADR SKIP（本次变更集边界类 0，含 ADR-0001 已备） | T6 |
| 6 | `check_spec_review_gate.sh` | 0 | SPEC_REVIEW SKIP（边界类 0） | T6 |
| 7 | `check_code_doc_drift.sh` | 0 | NO DRIFT（PORT/SERVICE/README/RESPONSIBILITY 四项 ✓） | T7 |
| 8 | `check_risk_register.sh` | 0 | CONSISTENT（STATUS_LEXICON 20 行 / STRUCT_DEBT_SYNC 8=8） | T7 |

## 4. 逐任务质量核验（DoD 打勾）

| ID | DoD 判据 | 实测证据 | 结论 |
|---|---|---|---|
| T2 | 脚本可跑 + 含 `agent_spec_coverage` + 判据 A–G + SSOT 无硬编码 | 门禁 3 PASS；日志含 `agent_spec_coverage=1.0`；脚本读 `gates.json→agent_spec` | ✅ 达标 |
| T3 | `agent_spec` 段登记齐 + 2 维度 mechanized | `gates.json` L139–170 段齐；L81–84 两维度 declared+mechanized=true | ✅ 达标 |
| T1 | 模板含三件套 + 授权模型表 + 机检清单 | `check_gate_first.sh` 通过（模板含块）；门禁 1 含模板项 ✓ | ✅ 达标 |
| T5 | 8/8 Agent 合规 | 门禁 3：8 个 `✓`；门禁 1 L2 层 24/24 ✓ | ✅ 达标 |
| T4 | 豁免无错配 + PERF 补块 | `grandfathered=[]`；门禁 4 `violations=[]`且 coverage=1.0 | ✅ 达标 |
| T7 | CI 步骤 + §9 命令 + INDEX + 漂移计数 + 基线 | `ci-cd.yml` 含步骤；AGENTS.md §9 9 条；门禁 1 52/52 | ✅ 达标 |
| T6 | ADR 覆盖判定 | ADR-0001 存在；门禁 5/6=SKIP（本次无边界类，机制待边界类变更时触发） | ✅ 达标（前置条件满足） |
| T8 | 8 门禁全绿 | 门禁 1–8 退出码全 0 | ✅ 达标 |

## 5. 关键决策与开口

- **决策（ADR-0001）**：**不**把 Agent `tools:` 硬收敛到「运行时 8 工具白名单」——不可机械复现且与声明空间语义冲突；改以「声明空间上界（19）+ 只读集（6）+ 读写分离机检」为可判定口径，**运行时实际可用性登记为开口**（待运行环境接入后再机械化）。
- **残留开口**：`grandfathered` 清空后，若后续出现「规则引入前存量治理资产」需重新登记并带 `review-by`，否则到期自动失效形成强制收敛。

## 6. 回滚总策略

- **代码/脚本**：`scripts/check_agent_spec.sh` 删除 + CI 步骤移除 + `gates.json→agent_spec` 段移除。
- **文档/模板**：逐文件 `git checkout`（`AGENT_TEMPLATE.md` / 8 Agent / `INDEX.md` / `SKILL_SCOPE.md` / `AGENTS.md §9` / `PERF_INDICATORS.md`）。
- **决策**：ADR-0001 保留取代链，不物理删除历史决策。

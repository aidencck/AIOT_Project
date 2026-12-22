# ADR-0001：Agent 定义的运行时能力边界与工具授权模型

| 项 | 内容 |
|---|---|
| 状态 | 已接受 |
| 日期 | 2026-12-22 |
| 决策人 | TL / 平台（架构治理） |
| 关联风险 | 见 `.trae/knowledge/known-risks.md`（Agent 规格漂移 / 过度授权类结构缺口） |
| 关联需求/PR | `.trae/documents/aiot-agent-spec-remediation-tasklist.md`（T1–T8） |
| 取代/被取代 | 无 |

## 背景与问题

`.trae/agents/*.md` 是 Trae 项目级 sub-agent 的定义源，其 YAML frontmatter 的 `name`/`description`/`tools` 直接决定：① 该 Agent 触发语义；② 该 Agent 可调用的运行时工具集合。此前该层**无门禁托管**，暴露三处根因：

1. **规格漂移**：6 个 read-only 分析 Agent（consistency-analyzer / schema-validator / security-auditor / spec-reviewer / system-boundary-analyzer / test-coverage-analyzer）的 `description` 为英文，未含中文触发词，与 SKILL_TEMPLATE 的中文化约定不一致；文件内计数漂移（`vibe-ops-master.md` 写「5 个 read-only Agent + 8 个 Skill」，实为 6 + 9）。
2. **过度授权**：只读 Agent 的 `tools:` 与写/执行工具无边界约束，声明集无人校验（读写分离红线无机械化）。
3. **注册表漂移**：`scripts/check_trae_baseline.sh::REQUIRED_AGENTS` 与文件系统实际 Agent 集合单向下沉，新增/删除 Agent 无人拦。

冲突点：判定「过度授权」需要一个「运行时工具授权上界」。**项目内不存在该上界的机器可读清单**（`~/.trae` 无工具授权清单文件），若凭观察硬编码一个「运行时白名单」，将把不可验证的假设固化为门禁判据（违反止损式决策与「无证据不行动」）。

## 决策

**以「声明空间上界 + 读写分离」代替「运行时可用性」作为可机械判定的授权边界，全部下沉到 SSOT `.trae/governance/gates.json → agent_spec`，由 `scripts/check_agent_spec.sh` 机械判定。**

- `allowed_tools` = 允许声明的工具上界（= 声明空间），当前 19 项（只读集 6 + 写/执行集 3 + 编排集 10）。
- `read_only_tools` = 只读集 6 项（Read / Glob / Grep / LS / SearchCodebase / GetDiagnostics）。
- **硬门禁**：read-only Agent 的 `tools` ⊆ `read_only_tools`（读写分离红线）；任意 Agent 的 `tools` ⊆ `allowed_tools`。
- **不**强制收敛到某个「运行时 8 工具白名单」：该清单在本仓库不可复现（见下方证据），强推即为不可验证假设。
- 「声明工具是否在运行时实际可用」（runtime-availability reconciliation）**登记为开口**，待运行时工具清单（manifest）落仓后另立维度机械化。

证据（可复现）：
- `scripts/check_agent_spec.sh --json` → `agent_spec_coverage=1.0`（8/8），`violations=[]`。
- `.trae/governance/gates.json → agent_spec`（allowed_tools / read_only_tools / required_agents）。
- 运行时实测：`prototype-designer` 的运行时工具集含 `RunCommand`、`consistency-analyzer` 含 `Skill`，故「8 工具」不足以刻画真实授权面，佐证不应硬编码运行时白名单。

## 备选方案

| 方案 | 说明 | 成本 | 风险 | 结论 |
|---|---|---|---|---|
| A（采纳） | 声明空间上界（19）+ 只读集（6）+ 读写分离机检；运行时可用性登记为开口 | 低 | 不能拦截「声明了运行时缺失的工具」 | 采纳：可机械判定、零不可验证假设 |
| B | 硬编码「运行时 8 工具白名单」并强制所有 Agent 收敛至 8 | 中 | 判据不可复现；会误删合法声明（RunCommand/Skill），并可能阻断合法能力 | 否决：把观察当事实，违反止损式决策 |
| C | 不建门禁，仅人工评审 Agent 定义 | 低 | 三处根因全部无机械化，随时间复发 | 否决：与「门禁可度量」第一性原理冲突 |

## 影响面

| 维度 | 影响 | 需同步项 |
|---|---|---|
| 表结构 | 无 | — |
| 服务职责 | 无 | — |
| 路由/接口 | 无 | — |
| 事件/DTO | 无 | — |
| 前端 | 无 | — |
| 治理 SSOT | 新增 `agent_spec` 段 + 2 条 `governance_dimensions`（`agent_frontmatter_contract` / `agent_tools_bound`） | `.trae/governance/gates.json` |
| 门禁脚本 | 新增 `scripts/check_agent_spec.sh`，接入 CI job `trae-memory-baseline` | `.github/workflows/ci-cd.yml` + `AGENTS.md` §9 |
| Agent 定义 | 8 个 Agent：`description` 中文化 + 补 GATE-FIRST 块 + 计数漂移修正 | `.trae/agents/*.md` |
| 模板/清单 | 新增 `.trae/templates/AGENT_TEMPLATE.md`；修正 `SKILL_SCOPE.md` / `INDEX.md` 漂移 | `.trae/templates/`、`.trae/checklists/`、`.trae/sources/` |

## 落地子任务拆分

1. `scripts/check_agent_spec.sh`：实现 A–G 七项判据（frontmatter / name==stem / 中文触发词 / tools⊆allowed / read-only⊆read_only / 契约+cite / 注册表双向）。验收：`--json` 输出 `agent_spec_coverage=1.0` 且退出码 0。
2. `gates.json` 注册 `agent_spec` 段 + 2 条机械化维度 + 清空反向错配 `grandfathered[]`。验收：`check_gate_first.sh` 三件套齐备率 = 1.0。
3. 8 个 Agent 原子重构（中文化 / 漂移修正 / GATE-FIRST 块）。验收：`check_agent_spec.sh` 8/8 合规；`check_trae_baseline.sh --ci` 0 失败。
4. CI 接线（`trae-memory-baseline` 增步骤）+ `AGENTS.md` §9 + `INDEX.md`/`SKILL_SCOPE.md` 同步。验收：CI 步骤存在，门禁本地可复现。
5. 全量回归：7 门禁（baseline / vibe_gates / gate_first / adr / agent_spec / code_doc_drift / risk_register）全绿。

## 回滚策略

- 门禁脚本回退：移除 CI 步骤 `Verify Agent definition spec` 与 `AGENTS.md` §9 对应行，即恢复「无该门禁」状态（不触碰业务代码）。
- SSOT 回退：删除 `gates.json → agent_spec` 段 → `check_agent_spec.sh` 以退出码 2（SSOT 缺失）明确失败，而非静默放行。
- Agent 定义回退：`git checkout -- .trae/agents/*.md` 恢复旧定义（旧定义无 GATE-FIRST 块，退回后 GATE_FIRST 门禁将按「新增文件缺块」重新报错，从而强制重新决策，保留取代链）。

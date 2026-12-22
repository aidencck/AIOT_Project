<!--
  Agent 定义工程化模板（AGENT_TEMPLATE）

  用法：
    1. 复制下方「模板本体」到 .trae/agents/<agent-name>.md，替换所有 <...> 占位符。
    2. 同步 .trae/governance/gates.json → agent_spec.required_agents（注册表双向一致）。
    3. 通过文末「落地门禁（机检 7 项）」后上线。

  口径 SSOT：.trae/governance/gates.json → agent_spec（允许集 / 只读集 / 注册表 / 度量字段）
  门禁脚本：scripts/check_agent_spec.sh（CI job：trae-memory-baseline）
  附录（工具授权模型 / 机检清单）仅供评审参考，复制模板本体时忽略。
-->

---
name: "<kebab-case 唯一名，须 == 文件名 stem>"
description: "<一句话职责（中文）>。当用户要求<触发词 A / B / C>时触发。"
tools: Read, Glob, Grep
---

<!-- GATE-FIRST
谓词: Agent 定义规格合规率 = 100%（硬门禁）
门禁脚本: scripts/check_agent_spec.sh
度量字段: agent_spec_coverage
-->

# <中文标题>

## 核心定位与边界
- **做什么**：<职责 1 句话>。
- **不做什么**：<越界项，注明改用哪个 Agent>。
- **事实源**：<权威文件路径（先读再分析）>。

## 触发条件
- 触发：<触发词 A / B / C>。
- 不触发（改用）：<维度 → 对应 Agent>。

## Workflow（顺序，禁跳步）
1. <步骤 1>
2. <步骤 2>
3. <步骤 3>

## Output format（回传四段式：结论/证据/改动建议/阻塞项）
- 结论: <verdict 及判定条件>。
- 证据: Table: <列1 | 列2 | 列3>（每条 cite 具体文件路径与行号）。
- 改动建议: <最小改动清单>。
- 阻塞项: <需用户决策的项>。

## 验收口径
- 通过 = <可度量条件 A> 且 <条件 B>。
- 不通过 = <任一反例>。

## Rules
- read-only analysis. Do NOT modify files。（写/执行类 Agent 改为：写操作先触发 `NotifyUser` 审批，获确认后方可执行）
- cite file paths for every claim; distinguish verified facts from inference.

---

<!-- ============ 附录（评审参考，复制模板本体时忽略） ============ -->

## 工具授权模型（读写分离红线）

| 角色 | tools 取值范围 | 说明 |
|---|---|---|
| read-only 分析 Agent | ⊆ `agent_spec.read_only_tools` | 只读集 Read/Glob/Grep/LS/SearchCodebase/GetDiagnostics；**禁声明** Write/SearchReplace/RunCommand 等写/执行工具 |
| 执行/编排 Agent | ⊆ `agent_spec.allowed_tools` | 可含写/执行/编排工具；写操作仍须 `NotifyUser` 审批 |

> `agent_spec` 段为声明空间 SSOT：`allowed_tools` = 上界；`read_only_agents` 的 tools 必须 ⊆ `read_only_tools`。

## 落地门禁（机检 7 项，`scripts/check_agent_spec.sh`）

| # | 判据 | 方式 |
|---|---|---|
| A | frontmatter（--- 包裹）含 name/description/tools | 机检 |
| B | name == 文件名 stem | 机检 |
| C | description 含中文且含「触发」 | 机检 |
| D | tools 非空且 ⊆ allowed_tools | 机检 |
| E | read-only Agent 的 tools ⊆ read_only_tools | 机检 |
| F | 含契约（Output format / 验收口径）+ cite 证据要求 | 机检 |
| G | 文件系统 Agent 集合 == required_agents（双向集合相等） | 机检 |

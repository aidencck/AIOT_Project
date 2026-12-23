# Trae Agent / Skill / MCP / 子 Agent 体系拓扑与学习地图

> 定位：把「agent / skill / mcp / 子 agent」四类资产的定义、调用入口、耦合关系、治理归属，收敛为一张可快速学习的全局拓扑，解决「只见树木不见森林」的认知盲区。核心脉络：先分「系统级 vs 项目级」两个平面（谁提供、谁治理），再讲四类资产本质与三入口调用，最后落到治理门禁闭环。
> 适用：初次接手 Trae 协作体系的成员；需要判断「某个任务该用 Skill 还是 Agent 还是 MCP」的决策者。

## 0. 一句话心智模型

Trae 里只有 **3 个入口**驱动一切能力：

| 入口工具 | 作用 | 调用的资源 |
|---|---|---|
| `Skill` | 展开「怎么做」的方法论说明书 | Skill |
| `Task` | 派生一个自治子进程「去做」 | subagent（内置 + 项目 Agent） |
| `run_mcp` | 调外部工具「拿数据 / 执行」 | MCP server |

其余所有「agent / skill / mcp / 子 agent」都是这 3 个入口背后的**资源**，不是新的调用入口。

## 1. 全局拓扑

```mermaid
flowchart TB
    ROOT["主对话 AI（根，唯一能派生子进程的实体）"]
    ROOT -->|"Skill 工具"| SK["Skill（方法论提示词）"]
    ROOT -->|"Task 工具"| AG["subagent（自治子进程，一层限制）"]
    ROOT -->|"run_mcp 工具"| MC["MCP server（外部工具协议）"]

    SK -->|"内容内委托"| AG
    SK -->|"内容内指导"| MC

    AG --> AGI["内置 subagent（平台 23 个）"]
    AG --> AGP["项目 Agent（.trae/agents/ 8 个）"]

    MC --> MCPLAT["平台 MCP（Excel/Firecrawl/K8s/浏览器）"]
    MC --> MCPP["项目必选 MCP（Memory/Sequential/GitHub）"]
```

> 关键：`Skill` 与 `Agent`、`MCP` 之间是**内容内「委托/指导」**（间接耦合），不是工具直接调用。三个入口工具彼此隔离，各自只能调各自的资源。
> 上图是「横向拓扑」（谁连谁）；§2 是「纵向拓扑」（谁在哪个平面、谁治理谁），两者正交，合起来才是完整心智模型。

## 2. 系统级 vs 项目级双平面模型（区别 / 关联 / 运行时）

> 一句话：**系统级定「能做什么」（能力空间 + 入口工具 + 宿主权限），项目级定「本项目允许做什么、怎么做才合规」（白名单 + 读写分离 + SSOT + 门禁）。** 前者是 Trae 平台给的底座，后者是项目 `.trae/` 叠加的治理约束。

```mermaid
flowchart TB
    subgraph SYS["系统级（平台级）· 不在项目 .trae/ 治理根内"]
        T["3 入口工具：Skill / Task / run_mcp"]
        B["内置 subagent 23 个 + 内置 Skill + 插件 Skill"]
        PM["平台 MCP（Excel/Firecrawl/K8s/浏览器）"]
        H["宿主 Harness：~/.trae/permission/global.json"]
    end

    subgraph PRJ["项目级 · 项目仓库 .trae/ 治理根内"]
        AG8["项目 Agent 8（.trae/agents/）"]
        SK10["项目 Skill 10（.trae/skills/）"]
        MCP3["必选 MCP 3（Memory/Sequential/GitHub）"]
        GATE["治理门禁：check_agent_spec / check_vibe_gates / check_trae_baseline"]
    end

    T -->|"运行时驱动"| AG8
    T -->|"运行时驱动"| SK10
    T -->|"运行时驱动"| MCP3
    H -.->|"全局安全基线 HF1–HF4"| T
    GATE -.->|"项目级约束叠加"| AG8
    GATE -.->|"项目级约束叠加"| SK10
    GATE -.->|"项目级约束叠加"| MCP3
```

### 2.1 定义与边界

| 平面 | 定义 | 存放位置 | 治理归属 |
|---|---|---|---|
| **系统级（平台级）** | Trae 平台本身提供的能力底座（三入口工具 + 内置 subagent/Skill + 插件 + 平台 MCP + 宿主 Harness） | `~/.trae/`（宿主层）+ 平台/插件包 | Trae 平台官方（不可改，平台升级覆盖） |
| **项目级** | 项目仓库 `.trae/` 内自研的治理资产（Agent 8 + Skill 10 + 必选 MCP 3 + 治理根 L1–L4） | 项目仓库 `.trae/` | 产研负责人 / TL（项目自研，无个人署名） |

### 2.2 区别（六维对比）

| 维度 | 系统级（平台级） | 项目级 |
|---|---|---|
| 存放位置 | `~/.trae/` + 平台/插件包 | 项目仓库 `.trae/` |
| 治理归属 | Trae 平台官方 | 产研负责人 / TL |
| 可改性 | 不可改（平台升级覆盖） | 可改（受门禁约束） |
| 守护门禁 | `check_host_harness.sh`（宿主 Harness 审计 HF1–HF4） | `check_agent_spec.sh` / `check_vibe_gates.sh` / `check_trae_baseline.sh` |
| 能力上界 | 提供全部工具空间（`agent_spec.allowed_tools` **19 项**声明上界） | 项目内细化子集（`read_only_tools` **6 项**读写分离红线） |
| 影响域 | 全局（跨项目共享） | 单项目 |

### 2.3 关联（系统级 = 能力供给方，项目级 = 治理约束方）

- **层级关系**：系统级先给出「工具空间 + 入口 + 宿主权限」三样底座，项目级在其上叠加「白名单 + 读写分离 + SSOT + 门禁」四类约束。
- **`allowed_tools` 是系统级工具空间的「项目级声明子集」**：它不扩大系统能力，只划定「本项目 Agent 能碰哪些工具」。SSOT = `gates.json` 的 `agent_spec.allowed_tools`（19 项：`Read/Glob/Grep/LS/SearchCodebase/GetDiagnostics` + `Write/SearchReplace/RunCommand/CheckCommandStatus/StopCommand` + `Task/Skill/NotifyUser/AskUserQuestion/TodoWrite` + `get_goal/create_goal/update_goal`）。
- **`read_only_tools` 是读写分离红线**：6 个只读 Agent（`consistency-analyzer/schema-validator/security-auditor/spec-reviewer/system-boundary-analyzer/test-coverage-analyzer`）的 `tools` 必须 ⊆ `read_only_tools`（6 项：`Read/Glob/Grep/LS/SearchCodebase/GetDiagnostics`），无任何写/执行工具。
- **Skill↔Agent 绑定、Agent↔MCP 隔离**（见 §5）都是在系统级能力之上叠加的项目级约束。
- **宿主 Harness 是跨项目全局安全基线**：`check_host_harness.sh` 审计 `~/.trae/permission/global.json`，是系统级唯一的机械守护（HF1–HF4）；项目 Agent 工具边界是其在项目内的细化。

### 2.4 运行时关系（双平面如何一起工作）

```
主对话（根）收到任务
  │
  ├─ ① 系统级分派：判定走哪个入口工具（Skill / Task / run_mcp）
  │
  ├─ ② 宿主安全基线（系统级全局）：check_host_harness.sh HF1–HF4
  │       HF1 PRIVATE_DATA_WRITABLE  私密路径（~/.ssh/.aws/.kube/.env 等）∉ filesystem.readWrite
  │       HF2 EGRESS_CMD_NOT_ALLOW   危险/外发命令（curl/ssh-keygen/bash/mv 等）无 approval=allow@host
  │       HF3 SCENE_APPROVAL_HARDENING 场景审批硬化（commandAstDangerChecker/shellFileProtection/deleteToolApproval/mcpToolApproval）
  │       HF4 LETHAL_TRIFECTA        三要素不同时成立（私密可写 ∧ 网络默认 allow ∧ 对外命令 allow@host）
  │
  └─ ③ 项目级约束叠加（单项目局部）：
        ├─ 若 Task    → subagent 的 tools 受 allowed_tools（19 上界）+ 项目 Agent frontmatter 声明约束
        ├─ 若 run_mcp → 走 MCP 协议，受宿主 Harness 权限 + 项目 MCP 白名单（3 个必选）约束
        └─ 若 Skill   → 展开方法论，内容内再委托 Agent / 指导 MCP（回到 ②③）
```

- **时序**：先过系统级入口分派（①），再过宿主安全基线（②，全局），最后受项目门禁与工具边界（③，局部）双重约束。
- **分权**：系统级管「能不能调某个工具」（能力空间），项目级管「本项目该不该让 Agent 调、调了要不要留痕」（白名单 + 门禁 + SSOT）。
- **隔离**：系统级能力与项目级治理彼此不互相改写——平台升级覆盖系统级，项目门禁覆盖项目级，二者通过「入口工具在运行时驱动项目资产」这条边耦合。

## 3. 四类资产本质（一张表区分）

| 资产 | 入口工具 | 本质 | 是否自治 | 能否嵌套 | 存哪 |
|---|---|---|---|---|---|
| **Agent / 子 Agent（subagent）** | `Task` | 自治执行体，独立子进程，只回传最终结果 | 是 | **否（一层限制，不能递归派生）** | `.trae/agents/` + 平台内置 |
| **Skill** | `Skill` | 方法论提示词，展开进主对话指导「怎么做」 | 否（在主对话内展开） | 是（可指导调 Agent/MCP） | `.trae/skills/` + 平台/插件 |
| **MCP** | `run_mcp` | 外部工具服务器（标准协议） | — | — | `~/.trae/mcps/` + 平台/插件 |
| **子 Agent** | —（概念） | `subagent` 的中文俗称，非独立资产 | — | — | — |

**盲区澄清 1**：`Agent` 与「子 Agent」是同一个东西。「子 Agent」只是强调它由主对话（父）派生。Trae 的 subagent **不能递归派生子 agent**，所以只有「主对话 → 子 agent」一层，不存在「agent 套 agent 多层」。

**盲区澄清 2**：`Skill` 与 `Agent` 可互转。平台里存在 `skill_agent_*`（如 `skill_agent_compliance-checker`、`skill_agent_performance-expert`），是把某个 Skill 包装成 Agent 的实例。Skill 是「方法论」，Agent 是「执行体」，前者可被后者封装。

## 4. 调用入口与工具边界（关键盲区）

| 入口 | 能直接调 | 不能直接调 | 间接通路 |
|---|---|---|---|
| `Skill` 工具 | Skill | Agent / MCP | Skill 内容里「委托」Agent、「指导」MCP |
| `Task` 工具 | subagent | Skill / MCP | subagent 内部工具集决定（通常无 run_mcp） |
| `run_mcp` | MCP | Skill / Agent | — |

**项目 Agent 的工具边界**：项目只读 Agent 的 `tools` frontmatter 只声明 `Read, Glob, Grep, LS, SearchCodebase, GetDiagnostics`，**不含 MCP**。即：项目 Agent 只做静态只读分析，MCP 调用（GitHub/Memory 等）只发生在主对话。

## 5. 耦合关系（核心章节）

### 5.1 Skill ↔ Agent 绑定（三类语义，SSOT = `SKILL_TEMPLATE.md` 附录）

| Skill 类型 | 绑定 Agent | 执行体 | 项目实例 |
|---|---|---|---|
| 只读分析类 | `.trae/agents/xxx.md`（必填） | 项目 read-only Agent | aiot-security-audit → security-auditor |
| 运维执行类 | 无（`—`） | 内置 subagent + 命令 | aiot-remote-dev → devops-architect + `./aiotctl` |
| 编排/产品/文档类 | 无（`—`） | 直接执行 | vibe-ops-master / product-agent / project-doc-agent |

> 规则：Skill 只「声明」不「执行」，与 Agent 接口隔离，为独立成微服务/拆仓预留解耦边界。

### 5.2 Agent ↔ MCP 隔离

- 项目 Agent（含只读 6 个）**不用 MCP**，tools 只读静态。
- MCP 由主对话经 `run_mcp` 调用，或由 Skill 内容「指导」主对话调用（如 `aiot-github-ops` → `mcp_GitHub`）。
- 结果：Agent 是「分析脑」，MCP 是「外部手脚」，二者通过主对话串联，不直接耦合。

### 5.3 编排 → 子 Agent（一层约束）

- `vibe-ops-master`（编排脑）通过 `Task` 分派 6 个 read-only Agent + 内置 subagent（backend/frontend/general_purpose_task）。
- 子 Agent 回传四段式 `结论 / 证据 / 改动建议 / 阻塞项`，不回写文件。
- 一层限制：子 Agent 不能再派孙 Agent，编排决策收敛在主对话。

### 5.4 Skill ↔ MCP（间接）

- 部分 Skill 内部封装了外部能力，但**不直接走 MCP 协议**：如 `lark-*` 走 `lark-cli`（飞书 OpenAPI），`aiot-github-ops` 走 `mcp_GitHub` + `gh` CLI 双通道。
- 判据：是否走 `run_mcp` 协议 = 是否是真 MCP；走 CLI/SDK = 是「等价能力」，不是 MCP。

## 6. 项目治理根（L1–L4，SSOT = `AGENTS.md` §5）

| 层 | 资产 | 数量 | 守护门禁 |
|---|---|---|---|
| **L4 治理层** | gates.json / .cursorrules / AGENTS.md / knowledge / checklists / templates | — | `check_vibe_gates.sh` + `check_gate_first.sh` |
| **L1 策略层** | 项目 Skill（`.trae/skills/`） | 10 | `check_trae_baseline.sh`（白名单）+ fuzzy |
| **L2 执行层** | 项目 Agent（`.trae/agents/`） | 8 | `check_agent_spec.sh`（7 项机检） |
| **L3 工具层** | 必选 MCP | 3（Memory/Sequential/GitHub） | `check_trae_baseline.sh`（四子系统 64/64） |

> 治理铁律：**每个资产必须绑定「守护门禁 + 度量字段 + 失效判据」三件套**；只挂存在性、无机械守护的仅算素材（如 `.trae/documents/`），不入治理根。

## 7. 完整资产清单

### 7.1 项目 Agent（8，`.trae/agents/`）

| Agent | 角色 | 绑定 Skill |
|---|---|---|
| vibe-ops-master | 编排脑（可写） | — |
| consistency-analyzer | 数据正确性（完整性+一致性+幂等） | aiot-consistency |
| schema-validator | AI 诊断 schema 契约 | aiot-schema-validator |
| security-auditor | 只读安全审计 | aiot-security-audit |
| spec-reviewer | AC 对齐独立校验 | — |
| system-boundary-analyzer | 架构边界/可剥离 | aiot-system-boundary |
| test-coverage-analyzer | 测试覆盖缺口 | aiot-test-coverage |
| prototype-designer | 原型产出（可写） | product-prototype |

### 7.2 项目 Skill（10，`.trae/skills/`）

- 只读分析 5：aiot-security-audit / aiot-consistency / aiot-schema-validator / aiot-test-coverage / aiot-system-boundary
- 运维/连接器 2：aiot-remote-dev / aiot-github-ops
- 产品/文档 3：product-agent / product-prototype / project-doc-agent

### 7.3 平台方（内置 + 插件，属系统级，未入项目治理根）

| 类别 | 代表 |
|---|---|
| 内置 subagent（架构/工程） | backend/frontend/devops-architect、comprehensive-code-analyzer、ui-designer、performance-expert、api-test-pro、ai-integration-eng |
| 内置 subagent（质量/自动化） | issue-triage-classifier、compliance-checker、Playwright、browser_use、Figmadesiger、search、general_purpose_task |
| 内置 Skill | architecture-architect、TRAE-debugger、project-manager、schedule、skill-creator、lark-apps |
| 插件 Skill（trae-remote-official） | dev-skills、development-skills、coderabbit、chrome-devtools、build-web-apps、lark、expo、zotero 等 |
| 平台 MCP | mcp_Excel、mcp_Firecrawl、mcp_Kubernetes、mcp_Chrome_DevTools_MCP 等 |

## 8. 快速学习路径（8 步，从「是什么」到「怎么用」）

1. **认 4 类本质**：读 §3 一张表，记住「Agent=执行体、Skill=说明书、MCP=外部手脚、子Agent=Agent 的俗称」。
2. **认双平面**：读 §2，记住「系统级=能力底座（`~/.trae/`+平台，不可改）、项目级=治理约束（`.trae/`，受门禁）」。
3. **认 3 个入口**：读 §4，记住「Skill 工具→Skill、Task→subagent、run_mcp→MCP」，三者隔离。
4. **认一层限制**：读 §3 盲区澄清 1，记住「子 Agent 不能递归」，破除「多层嵌套」误解。
5. **认绑定三类**：读 §5.1，记住 Skill 分「只读/运维/编排」三类，各自绑定 Agent 或 subagent 或直接执行。
6. **认隔离边界**：读 §5.2，记住「项目 Agent 不碰 MCP」，MCP 只在主对话。
7. **认治理根**：读 §6，记住 L1 管 Skill、L2 管 Agent、L3 管 MCP、L4 管规则，每层绑门禁。
8. **认门禁闭环**：跑 `bash scripts/check_agent_spec.sh` + `check_vibe_gates.sh`，理解「资产→门禁→度量字段→失效判据」四件套。

## 9. 盲区清单与排查法

### 9.1 认知盲区（本体系学习要破除的）

| 盲区 | 正解 |
|---|---|
| 「Agent 可以嵌套多层」 | 只有一层，子 Agent 不能递归 |
| 「Skill 和 Agent 是同一个东西」 | 可互转（skill_agent_*），但本质不同：Skill=方法论，Agent=执行体 |
| 「MCP 就是工具」 | MCP 是「协议化外部工具」，走 run_mcp；CLI/SDK（gh/lark-cli）是等价能力非 MCP |
| 「项目 Agent 能调 MCP」 | 不能，项目只读 Agent 的 tools 只读静态，MCP 只在主对话 |
| 「系统级与项目级是同一个东西」 | 两个平面：系统级在 `~/.trae/`+平台（不可改，宿主 Harness 守护），项目级在 `.trae/`（可改，项目门禁守护） |

### 9.2 体系能力盲区（前序梳理已识别，待补）

| 盲区 | 现状 | 建议动作 |
|---|---|---|
| 架构师「方向/数据」两维无项目级封装 | 依赖内置 architecture-architect，不在治理根 | 项目化 architecture-architect Agent |
| 验证层平台能力空白 | api-test-pro / performance-expert / compliance-checker 未入治理根 | 纳入 G2/G6/G7 门禁 |
| 架构师→子 Agent 调度关系散落 | WBS / product-agent SKILL / vibe-ops-master 三处 | 收敛为单一 SSOT 责任矩阵 |

### 9.3 排查法（遇到「不知道用谁」时的决策树）

```
任务是否只读分析？ ──是──> 查 §7.1 项目 Agent 六维，选对应 Agent（经 Skill 或直接 Task）
        │否
任务是否外部工具？ ──是──> 查 §7.3 MCP，run_mcp 调用
        │否
任务是否执行/产出？ ──是──> 内置 subagent（backend/frontend/devops-architect）或项目 prototype-designer
        │否（方法论/流程）──> 查 §7.2 项目 Skill 或 §7.3 内置 Skill
```

## 10. SSOT 指针

- 资产索引：[.trae/sources/INDEX.md](../../../.trae/sources/INDEX.md)
- Agent 模板：[.trae/templates/AGENT_TEMPLATE.md](../../../.trae/templates/AGENT_TEMPLATE.md)
- Skill 模板：[.trae/templates/SKILL_TEMPLATE.md](../../../.trae/templates/SKILL_TEMPLATE.md)
- Skill 白名单：[.trae/checklists/SKILL_SCOPE.md](../../../.trae/checklists/SKILL_SCOPE.md)
- 治理根图：[AGENTS.md](../../AGENTS.md) §5
- Agent 规格 SSOT（allowed_tools/read_only_tools）：[.trae/governance/gates.json](../../../.trae/governance/gates.json) `agent_spec`
- 宿主 Harness 审计 SSOT（HF1–HF4）：[.trae/governance/gates.json](../../../.trae/governance/gates.json) `host_harness`

## 11. 核心专家复盘修复教学（元层 SOP：如何快速复盘并修复本文档）

> 定位：本文档本身是「体系拓扑」类知识地图。核心专家复盘这类文档，不走「读一遍改错别字」的低效路径，而走「对账 SSOT → 五维审查 → 分级止损 → 硬门禁验收」的机械化四步。本节把这套方法沉淀为可复用的教学 SOP，并附本次复盘的真实修复记录。

### 11.1 复盘心法：先对账，后修字

**专家的第一动作是「对账」，不是「改字」。** 两条铁律：

- 凡**不能回溯到 SSOT** 的数字 = P0 待修复点（数字必须能指到 `gates.json` / `AGENTS.md` / `check_*.sh` 的字段或行）。
- 凡**有机械锚点**的叙述保留，**无锚点的叙事**收敛删除（呼应 AGENTS.md §0「无锚点的叙事不入册」）。

### 11.2 四步收敛法（定方向 → 收资源 → 建机制 → 卡结果）

**Step 0 · 定方向：文档「身份三问」**

| 问 | 判据 | 本文档答案 |
|---|---|---|
| 读者是谁 | 决定颗粒度 | 初次接手者 + 决策者 |
| 唯一价值 | 一句话能否说清 | 一张图讲清四类资产 + 双平面，解决盲区 |
| SSOT 源头 | 每条口径上溯到哪 | `AGENTS.md` §5（治理根）+ `gates.json`（`agent_spec`/`host_harness`） |

**Step 1 · 收资源：SSOT 对账清单（机械判据，全绿才继续）**

| 口径 | 应等于 | 溯源锚点 |
|---|---|---|
| 项目 Agent 数 | 8 | `gates.json.agent_spec.required_agents` |
| 项目 Skill 数 | 10 | `check_trae_baseline.sh` 白名单 |
| 必选 MCP 数 | 3 | `check_trae_baseline.sh` L3 |
| `allowed_tools` | 19 项 | `gates.json.agent_spec.allowed_tools` |
| `read_only_tools` | 6 项 | `gates.json.agent_spec.read_only_tools` |
| 只读 Agent 数 | 6 | `gates.json.agent_spec.read_only_agents` |
| 宿主安全维度 | HF1–HF4 | `gates.json.host_harness` + `check_host_harness.sh` |

**Step 2 · 建机制：五维审查（每维一条可判定谓词）**

| 维度 | 判据 | 失效动作 |
|---|---|---|
| 覆盖性 | 「定义/调用/耦合/治理/运行时」五问全答 | 补章节 |
| 正交性 | 横向拓扑（§1）与纵向拓扑（§2）无重叠遗漏 | 合并 / 拆分 |
| 交叉引用 | 章节编号 + 链接 + 锚点三者一致 | 修引用 |
| 单一信源 | 同一口径只出现一次，其余为投影 | 去冗余 |
| 可学习性 | 一张表讲清一件事，无「散文段落堆数据」 | 重排成表 |

**Step 3 · 卡结果：分级止损 + 硬门禁验收**

| 级别 | 定义 | 动作 |
|---|---|---|
| P0 | 数字与 SSOT 不符 | 立即修（数据错误会误导决策） |
| P1 | 结构断裂 / 交叉引用失效 | 立即修 |
| P2 | 盲区遗漏 / 学习路径缺步 | 补行 / 补步 |
| P3 | 无锚点叙事冗余 | 删除或收敛 |

**三条硬门禁（全绿 = 复盘完成）：**

1. 每个数字可回溯到 SSOT 文件 + 字段名；
2. 每个交叉引用指向存在的章节；
3. 每个盲区行有「正解」列。

### 11.3 本次复盘实战记录（把 SOP 用在自己身上）

用 §11.2 的 SOP 复盘本文档，实际命中 3 处修复点：

| 级别 | 问题 | 修复 |
|---|---|---|
| P0 | `allowed_tools` 误写「17 项」 | 对账 `gates.json.agent_spec.allowed_tools`，修正为 **19 项** |
| P1 | 新增 §2 双平面后全文章节断裂 | 全文重编号，交叉引用全部重指（§4→§5 耦合、§6→§7 清单、§7→§8 学习路径、§8→§9 盲区） |
| P2 | 学习路径缺「双平面」一步、盲区表缺「系统级 vs 项目级混淆」行 | 学习路径 7→8 步补「认双平面」；盲区表补混淆澄清行 |

> 教学结论：**复盘的本质是「让每一处断言可回溯、可判定、可验收」，不是「读一遍」。** 用「对账 → 五维 → 分级 → 门禁」四步，任何核心专家可在一次会话内完成一份体系文档的复盘与修复。

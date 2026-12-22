# 门禁先行清单（GATE FIRST）

> 定位：治机制根因 **M2（门禁单维/缺度量）/ M4（文档先行而非门禁先行）** 的核心纪律。
> 一句话：**任何对「托管事实」的治理变更，必须先产出「可判定谓词 + 门禁脚本指针 + 度量字段」三件套，三者齐备才允许合并。**
> 硬门禁判据（唯一口径）：治理类变更缺三件套 → CI 拒绝（`scripts/check_gate_first.sh`，job `governance-gate-first`）。

## 1. 适用对象（治理类变更识别）

治理类变更 = 变更集命中以下任一 glob（SSOT：`.trae/governance/gates.json → gate_first.governance_globs`）：

| glob | 覆盖资产 |
|---|---|
| `.trae/checklists/*.md` | 门禁清单 |
| `.trae/agents/*.md` | read-only 分析 Agent / 编排脑 |
| `.trae/skills/*/SKILL.md` | 项目 Skill |
| `.trae/governance/gates.json` | 门禁阈值/维度 SSOT |
| `scripts/check_*.sh` | 确定性门禁脚本 |
| `scripts/gen_*.sh` | 度量采集/生成脚本 |

> 判据：变更集 ⊆ 上述 glob 之外 → 非治理类 → 门禁 SKIP（RC=0）。

> **根规则文件（`AGENTS.md` / `.cursorrules`）的特殊处理**：二者是「规则本体」而非「托管事实」，其声明的治理维度由**独立门禁** `scripts/check_vibe_gates.sh` 的 `ROOT_RULE_GATE` 机械判定——即 `redline.domains_scope` 内每个文件都必须含全部红线 5 域（双向一致），对应 `gates.json → governance_dimensions` 的 `root_rule_domains`（`mechanized=true`）。故根规则文件不入本表 glob（避免与其声明块语义冲突），其门禁先行义务以「注册一条机械化维度」形式满足。

## 2. 三件套定义（缺一不可）

| # | 件 | 定义 | 机器可判定形式 |
|---|---|---|---|
| ① | **可判定谓词** | 该治理点是否成立的**布尔/数值判据**，必须含比较算符，禁止「感觉/大概/可能/酌情/视情况/适当/合理」 | 含 `= == != >= <= > <` 或「单调上升/单调下降」，且不含模糊词 |
| ② | **门禁脚本指针** | 执行该谓词的脚本路径，脚本必须在仓库存在且可执行 | 形如 `scripts/check_*.sh` / `scripts/gen_*.sh`，路径在仓库可达 |
| ③ | **度量字段** | 该谓词被采集/断言所落到的字段名，须为 `snake_case` 标识符 | 匹配 `^[a-z][a-z0-9_]{2,}$`，建议落 `status_snapshot.json` 或 `gates.json` |

三件套的「机器形态」= `gates.json → governance_dimensions.dimensions[]` 的一条：

```json
{ "id": "<度量字段 ③>", "declared": true, "mechanized": true, "gate": "<门禁脚本指针 ②> + <谓词 ①>" }
```

> 即：**新增一个托管事实维度 = 新增一条 `governance_dimensions` 记录**；`mechanized=true` 表示已机械化（`governance_landing_ratio` 分子 +1）。

## 3. 声明块语法（新增治理资产必带）

新增治理类资产（新文件或新增条目）必须在文件内携带声明块，供 `check_gate_first.sh` 机检：

```
<!-- GATE-FIRST
谓词: 治理类变更三件套齐备率 = 100%（硬门禁）
门禁脚本: scripts/check_gate_first.sh
度量字段: gate_first_coverage
-->
```

机检规则（`scripts/check_gate_first.sh`）：

1. `gates.json` 变更视为**机器形态豁免**（其 `governance_dimensions` 记录即三件套）。
2. **新增**的治理类文件（git 状态 `A`）必须含合法声明块，且块内 `门禁脚本` 路径在仓库存在。
3. **修改**的治理类文件：若旧版含声明块，新版不得移除（防回退）。
4. 任一不满足 → RC=1（CI 拒绝），并在输出列缺失项与修复指引。
5. **存量豁免**：先于本规则引入的治理资产可在 `gates.json → gate_first.grandfathered[]` 登记（须含 `path` / `reason` / `review-by`）。`review-by` 未到期时计入合规并单独列出；**到期后自动失效**，重新计入违规（强制存量债务收敛）。

## 4. 判定谓词与门禁脚本

| 项 | 内容 |
|---|---|
| 谓词 | 治理类变更三件套齐备率 = 100%（硬门禁） |
| 门禁脚本 | `scripts/check_gate_first.sh`（job `governance-gate-first`） |
| 度量字段 | `gate_first_coverage`（治理类变更中带合法声明块/机器形态的占比，落 `status_snapshot.json`） |
| 阈值 | =100%（硬门禁）；非治理类变更 = SKIP |
| 频率 | 每次 PR（CI 阻断） |
| 责任 | TL / 平台 |

## 5. 自检命令

```bash
bash scripts/check_gate_first.sh                      # 工作区/暂存区变更
bash scripts/check_gate_first.sh --base origin/main   # PR 相对基线
```

## 6. 与其它门禁的关系

- 本清单治 **M2 / M4**（治理变更缺度量、流程颠倒）。
- 与 `check_spec_review_gate.sh`（边界类 PR 的 AC 对齐报告）、`check_adr_gate.sh`（边界类 PR 的 ADR 留痕）互补，共同构成「治理变更必须有前置机械化」的闭环。
- 三件套齐备后，`governance_landing_ratio` 随 `mechanized` 维度数上升而单调上升——即体系在自我提升。

## 7. 存量豁免与生效下界（防回溯追责）

治理规则**只向前生效**，不对规则引入前的存量历史回溯追责——否则新规则一上线即「全红」，无法区分「历史债」与「本次违规」，门禁信誉归零。

| 门禁 | 豁免机制 | SSOT 口径 |
|---|---|---|
| 门禁先行 | 路径级存量豁免表（含 `review-by` 到期自动失效） | `gates.json → gate_first.grandfathered[]` |
| 边界类门禁（spec-review / ADR） | 引用级生效下界（只校验下界之后的变更） | `gates.json → spec_review.enforce_from`（留空则自动取「首次添加边界门禁脚本的提交」，未提交时回退当前 HEAD） |


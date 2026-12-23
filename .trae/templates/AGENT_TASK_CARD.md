# AGENT TASK CARD

## 1. 基本信息

- 任务名称：
- 发起人：
- 日期：
- 优先级：`P0 | P1 | P2`

## 2. 任务定义

- 目标（1 句话）：
- 范围（服务/模块/目录）：
- 产品能力映射（capability id + 任务号，取自 `.trae/governance/capability-register.json`；非产品任务填 `N/A`）：
- 风险映射（**必填**，取自 `.trae/knowledge/known-risks.md`：`S*`/`R*`/`D*`/`F*` 风险号，逗号分隔；无关联填 `N/A`）：
- 禁区（禁止改动范围）：
- 完成定义（DoD）：

### 2.1 编码前 Pre-flight 反模式自检（必填）

> 对照 `.cursorrules` §10（通用 AI 反模式）+ §10.1（本仓库特有反模式）；命中即须在实现前给出规避动作，未命中填 `N/A`。

| 反模式 | 命中 | 规避动作 |
|---|---|---|
| 静态管理页 XSS（§10.1，`escapeHtml`） | ☐ | |
| 二类 Redis 键前缀错配（§10.1，`buildGlobalKey`） | ☐ | |
| AI 诊断上下文空壳化（§10.1，完整度兜底） | ☐ | |
| Stream 消费者无背压（§10.1，PEL 监控/上限） | ☐ | |

## 3. 调度计划

- Skill（先选 1 个，按任务类型）：
  - 只读分析类：`aiot-security-audit` / `aiot-consistency` / `aiot-schema-validator` / `aiot-system-boundary` / `aiot-test-coverage`
  - 运维执行类：`aiot-remote-dev`
  - 编排/产品/文档类：`product-agent` / `project-doc-agent`
- 分析段并行计划（read-only Agent，按需勾选维度）：
  | 维度 | Agent | 勾选 |
  |---|---|---|
  | 安全 | security-auditor | ☐ |
  | 一致性/幂等 | consistency-analyzer | ☐ |
  | 测试覆盖 | test-coverage-analyzer | ☐ |
  | 架构边界 | system-boundary-analyzer | ☐ |
  | Schema | schema-validator | ☐ |
- 执行段（1 个，按改动类型）：
  - 通用修复：`general_purpose_task`
  - 后端：`backend-architect`
  - 前端：`frontend-architect`
  - 性能：`performance-expert`

## 4. 回传格式（强制）

- 结论：
- 证据（文件/脚本/测试）：
- 改动建议：
- 阻塞项：
- 执行期发现（**必填**，见 §5）：

## 5. 执行期发现（必填，发现 → 裁决 → 回写）

> 每个执行 / 分析段 subagent 必须在回传中产出本条；**无发现须显式声明「本轮无发现」**，不得留空。
> 处置：逐条汇入 `.trae/knowledge/known-risks.md` 的 **F 行台账**（8 列：`id`/`finding`/`source`/`severity`/`evidence`/`decision`/`rationale`/`status`），由 `scripts/check_findings_triage.sh` 机械校验（口径 SSOT = `.trae/governance/gates.json → findings_triage`）。

| # | 发现 | 来源 | 严重度 | 证据（≥1 `反引号`机器锚点） | 裁决 | 裁决依据 | 状态 |
|---|---|---|---|---|---|---|---|
| F? |  |  | `P0\|P1\|P2` |  | `fix\|defer\|wontfix` |  |  |

- 裁决约束：`fix` ⟹ 状态命中受控词表（已修复/已解决/已关闭/已落地/已完成）；`defer` ⟹ 裁决依据非空且含到期日 `YYYY-MM-DD`；`wontfix` ⟹ 裁决依据非空。
- 无发现时填：本轮无发现

## 6. 验收与留痕

- 验收结果：`通过 | 有条件通过 | 不通过`
- 验收证据链接：
- 风险残留：
- 下一步动作（owner + ddl）：

## 7. 复盘

- 本次有效做法：
- 本次失败做法：
- 可复用模板沉淀位置：

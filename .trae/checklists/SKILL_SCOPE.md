# Skill 白名单与禁用治理清单（SKILL SCOPE）

## 目标
把「本项目该用哪些 Skill、禁用哪些无关 Skill」固化为仓库级约束，避免同类任务在不同机器/场景下因 Skill 能力漂移导致输出不可预测。白名单是唯一事实源，巡检脚本 `scripts/check_trae_baseline.sh` 据此核对。

## 白名单（本项目必须可用，按用途分组）

### 项目专属（P0 必选，已版本化到 `.trae/skills/`）
| Skill | 用途 | 绑定 Agent | 门禁 |
|---|---|---|---|
| `aiot-remote-dev` | G0–G7 全生命周期运维/发布/回滚/观测 | —（执行依赖内置 `devops-architect`） | Gate 硬门禁 |
| `aiot-github-ops` | GitHub 连接器统一入口（MCP/gh CLI 双通道 + 26 工具能力全景 + G1–G4 缺口补位） | —（执行依赖 `mcp_GitHub` + `gh` CLI） | SSOT 仓库无硬编码 + 写操作有审批 |
| `aiot-security-audit` | 只读安全审计 | security-auditor | 无 Critical/High |
| `aiot-consistency` | 数据链路一致性/幂等分析 | consistency-analyzer | 业务幂等键无缺失/无随机UUID + 重试队列有终止条件 |
| `aiot-schema-validator` | AI 诊断 schema/枚举校验 | schema-validator | 100% 归一化 + 三处词表一致 |
| `aiot-test-coverage` | 测试覆盖缺口分析 | test-coverage-analyzer | 活跃链路无 P0 缺失 |
| `aiot-system-boundary` | 系统边界/依赖七维分析 | system-boundary-analyzer | 七维齐全 + cite |
| `product-agent` | 需求→PRD→验收→闭环矩阵 | — | 每条可门禁 |
| `product-prototype` | 需求→线框/高保真/可交互原型→分享链接 | prototype-designer | 核心流程可点通 + 本地可打开 |
| `project-doc-agent` | 文档体系化 L0–L4/质量评估/Wiki 同步 | — | 质量门禁 F≥3 且 S≥2 |

> 绑定 Agent 列仅指 `.trae/agents/` 下的项目自研 Agent。`devops-architect` 为内置 subagent（非项目资产）；`vibe-ops-master` 为上层编排者，调度全部 10 个 Skill 与 6 个 read-only Agent（security-auditor / consistency-analyzer / schema-validator / spec-reviewer / test-coverage-analyzer / system-boundary-analyzer），不属单个 Skill 的绑定对象。

### 通用方法（P1 可选）
- `architecture-architect`（架构/边界类）
- `project-manager`（拆解/推进类）
- `TRAE-code-review`（代码审查）
- `TRAE-debugger`（运行时调试）

## 禁用清单（本项目约定禁用，未落地全局开关）

> 说明：以下 Skill 均为全局能力，Trae 的 Skill 开关是全局级（`~/.trae/skill-config.json`），无法按项目单独禁用。为避免误伤其他项目（如 `morena-remote-admin` 在 morena 项目仍需使用），本项目采用**约定禁用**：在 AIOT-java 项目中不触发以下 Skill，而非修改全局开关。若确需跨项目全局禁用，走「变更门禁」第 3 条。

| Skill | 禁用原因 |
|---|---|
| `linkedin-content` | 社媒内容，与 AIoT 后端无关 |
| `twitter-automation` | 社媒自动化，与 AIoT 后端无关 |
| `youtube-downloader` | 视频下载，与 AIoT 后端无关 |
| `product-image-md-extractor` | 电商图片抓取，与本项目无关 |
| `TRAE-generate-mini-app` | 小程序生成，非本后端链路 |
| `morena-remote-admin` | 面向 morena-api 项目，非本项目 |

## 变更门禁
1. 新增/禁用 Skill 必须先改本清单，再同步 `.trae/sources/INDEX.md`。
2. 移除「必选 Skill」需提交风险说明并获 TL 批准。
3. 全局禁用动作（如需跨项目生效）：
   ```bash
   # 编辑 ~/.trae/skill-config.json 的 disabledSkills 数组，加入禁用项名称
   # 改动后重开 Trae 会话生效
   ```

## 巡检触发
- 手动：`bash scripts/check_trae_baseline.sh`
- 建议：接入 CI（门禁失败退出码非 0）

## 跨层门禁登记（系统级 Skill 声明脚本 ↔ 项目内锚点）

> 定位：系统级 Skill 包（`~/.trae/skills/**/scripts/`）声明的门禁脚本，若项目内无对应 `scripts/` 锚点，则形成「跨层黑盒」——项目 CI 无法复现、无法否证。下表把该类门禁显式登记以消除黑盒。状态枚举：`anchored`=项目内已落锚点；`degraded`=仅系统级承载、项目内无锚点；`planned`=声明存在但脚本未建。

| 脚本名 | 声明承载层 | 项目内锚点 | 状态 | 补齐触发条件 |
|---|---|---|---|---|
| `strategy_gate.sh` | 系统级 `~/.trae/skills/market-team-strategy` | 无 | degraded | 引入市场策略/定位 SSOT 产出物（`.agents/product-marketing.md`）时，在 `scripts/` 落锚点或显式声明为跨层依赖 |
| `analytics_gate.sh` | 系统级 `~/.trae/skills/market-team-analytics` | 无 | degraded | 引入市场度量卡/漏斗 SSOT 产出物时落锚点 |
| `prd_gate.sh` | 系统级 `~/.trae/skills/product-team-prd` | 无 | degraded | 项目级 `product-agent` 产出 PRD 需机检时，在 `scripts/` 落锚点 |
| `docs_gate.sh` | 系统级 `~/.trae/skills/product-team-docs` | 无 | degraded | 项目级 `project-doc-agent` 产出文档需结构门禁机检时落锚点 |
| `check_metering.sh` | 项目级（`scripts/` 承载） | `scripts/check_metering.sh` | anchored | 已建成：挂 `commercial-metering` 能力（`evidence.kind=gate`）与 CI `metering-guard`；口径 SSOT = `gates.json#metering_closure` |

> 维护：`human` 锚点 —— 逐条复核承载层脚本是否已落项目锚点。项目级 Skill（`product-agent` / `product-prototype` / `project-doc-agent`）为系统级 `product-team-*` 的**项目绑定层**，通用逻辑不在此重复承载（见各 `SKILL.md` 顶部声明）。

<!-- GATE-FIRST
谓词: 跨层门禁登记项齐备率 = 100%（每项含承载层 + 状态 + 补齐触发条件）
门禁脚本: scripts/check_gate_first.sh
度量字段: cross_layer_gate_registry
-->


---
status: current
owner: 产研负责人
fact_source: scripts/sync_wiki.sh + wc -l 实测 + docs/README.md
updated_at: 2026-12-23
---

# 文档碎片化台账（DOC_FRAGMENTATION_LEDGER）

> 目的：收敛文档碎片化——建立「单一事实源 + 派生/归档」判定与索引。
> **本文件只登记，不删除、不移动、不重命名任何既有文件。**
> 判定原则对齐 `AGENTS.md` §0.2 不变式 I1：同一口径只允许一个信源，其余均为带校验位的投影。
> 数据来源：`wc -l` 实测 + `bash scripts/sync_wiki.sh --check`（权威漂移检测器）。
> 事实源地图（SSOT Map）见 [`docs/README.md` §3.1](README.md)。

## 1. 同步方向判定（源 / 投影）

- **结论**：源（SSOT）= 主仓库 `docs/`（及根 `AIoT_IceMaker_Product_Definition.md`）；投影 = `.wiki-sync/`（GitHub Wiki 镜像仓库）。
- **依据 `scripts/sync_wiki.sh`**：
  - 第 13 行：`WIKI="$ROOT/.wiki-sync"`——镜像目标目录 = `.wiki-sync/`。
  - 第 16–54 行 `MANIFEST`：`<主仓库相对路径>|<wiki 相对路径>`，共 **34** 条映射。
  - 第 96 行：`strip_frontmatter "$ROOT/$src" > "$WIKI/$dst"`——从主仓库源**单向复制**到 `.wiki-sync/`（docs → wiki）。
  - 第 107–109 行：`git -C "$WIKI" add/commit/push origin master`——投影端只读推送。
- `.wiki-sync/` 是**多源扁平合并**投影目录：`docs/wiki/*.md`、`docs/*.md`、`docs/product/*.md` 与根产品定义均落 `.wiki-sync/`（`product/` 子目录保留），非 1:1 目录镜像。

## 2. 镜像目录对表（wc -l 实测）

| 源（主仓库） | 源文件数 | 源总行数 | 投影（`.wiki-sync/`） | 投影路径形态 | 进 manifest 的文件数 |
|---|---|---|---|---|---|
| `docs/wiki/` | 20 | 2853 | `.wiki-sync/` | 扁平 `<name>.md` | 18（另 2 个 `README.md` / `architecture-learning-map.md` 不进 manifest） |
| `docs/`（根历史专项） | 25 | 3062 | `.wiki-sync/` | 扁平 `<name>.md` | 11 |
| `docs/product/` | 10 | 1786 | `.wiki-sync/product/` | `<name>.md` | 4 |
| 根 `AIoT_IceMaker_Product_Definition.md` | 1 | 209 | `.wiki-sync/` | `<name>.md` | 1 |
| **投影目录合计** | — | — | `.wiki-sync/`（36 个 md，合计 4198 行；含 wiki-native `Home.md` / `_Sidebar.md`） | — | **34** |

**镜像目录对**（3 对目录级 + 1 个根文件级映射）：
1. `docs/wiki/` ↔ `.wiki-sync/`（扁平）
2. `docs/`（根历史专项） ↔ `.wiki-sync/`（扁平）
3. `docs/product/` ↔ `.wiki-sync/product/`
4. 根 `AIoT_IceMaker_Product_Definition.md` ↔ `.wiki-sync/AIoT_IceMaker_Product_Definition.md`

## 3. 同名文件明细表（实测 34 对）

> 内容差 = 剥离 YAML frontmatter 后 `diff A B` 的行数（0 = 干净投影；>0 = 漂移）。
> 判定：来源为 A（主仓库）＝源、B＝投影；内容差 > 0 记「双份漂移」。

| # | 文件名 | 路径A（源） | 行数A | 路径B（投影） | 行数B | 内容差 | 判定 |
|---|---|---|---|---|---|---|---|
| 1 | 2026Q3-technology-roadmap-v1.0.0.md | `docs/wiki/` | 88 | `.wiki-sync/` | 82 | 0 | 源 / 投影 |
| 2 | 2026Q3-technology-roadmap-v1.1.0.md | `docs/wiki/` | 113 | `.wiki-sync/` | 107 | 0 | 源 / 投影 |
| 3 | ai-native-delivery-backlog.md | `docs/wiki/` | 134 | `.wiki-sync/` | 128 | 0 | 源 / 投影 |
| 4 | ai-native-m0-blueprint.md | `docs/wiki/` | 129 | `.wiki-sync/` | 123 | 0 | 源 / 投影 |
| 5 | ai-native-overview.md | `docs/wiki/` | 39 | `.wiki-sync/` | 33 | 0 | 源 / 投影 |
| 6 | aiot-full-roadmap-2026Q3-2027Q2.md | `docs/wiki/` | 339 | `.wiki-sync/` | 333 | 0 | 源 / 投影 |
| 7 | capability-matrix.md | `docs/wiki/` | 55 | `.wiki-sync/` | 49 | 0 | 源 / 投影 |
| 8 | cloud-native-maturity-and-tenant-region-analysis.md | `docs/wiki/` | 248 | `.wiki-sync/` | 242 | 0 | 源 / 投影 |
| 9 | core-middlewares.md | `docs/wiki/` | 67 | `.wiki-sync/` | 61 | 0 | 源 / 投影 |
| 10 | current-architecture.md | `docs/wiki/` | 76 | `.wiki-sync/` | 70 | 0 | 源 / 投影 |
| 11 | device-status-performance-baseline-v1.0.0.md | `docs/wiki/` | 114 | `.wiki-sync/` | 108 | 0 | 源 / 投影 |
| 12 | device-status-performance-baseline-v1.1.0.md | `docs/wiki/` | 116 | `.wiki-sync/` | 110 | 0 | 源 / 投影 |
| 13 | environment-and-config.md | `docs/wiki/` | 77 | `.wiki-sync/` | 71 | 0 | 源 / 投影 |
| 14 | monitoring-and-alerting-status.md | `docs/wiki/` | 57 | `.wiki-sync/` | 51 | 0 | 源 / 投影 |
| 15 | planned-capabilities-register.md | `docs/wiki/` | 115 | `.wiki-sync/` | 109 | 0 | 源 / 投影 |
| 16 | system-optimization-roadmap.md | `docs/wiki/` | 102 | `.wiki-sync/` | 96 | 0 | 源 / 投影 |
| 17 | testing-and-troubleshooting.md | `docs/wiki/` | 107 | `.wiki-sync/` | 101 | 0 | 源 / 投影 |
| 18 | wiki-fact-verification-checklist.md | `docs/wiki/` | 53 | `.wiki-sync/` | 47 | 0 | 源 / 投影 |
| 19 | PROJECT_STATUS.md | `docs/` | 90 | `.wiki-sync/` | 74 | **151** | **双份漂移** |
| 20 | architecture_design.md | `docs/` | 152 | `.wiki-sync/` | 146 | 0 | 源 / 投影 |
| 21 | common_components_guide.md | `docs/` | 80 | `.wiki-sync/` | 74 | 0 | 源 / 投影 |
| 22 | database_architecture.md | `docs/` | 117 | `.wiki-sync/` | 111 | 0 | 源 / 投影 |
| 23 | ddd_and_api_contract.md | `docs/` | 131 | `.wiki-sync/` | 125 | 0 | 源 / 投影 |
| 24 | deployment_and_performance.md | `docs/` | 132 | `.wiki-sync/` | 126 | 0 | 源 / 投影 |
| 25 | development_standards.md | `docs/` | 146 | `.wiki-sync/` | 140 | 0 | 源 / 投影 |
| 26 | iteration_and_release_plan.md | `docs/` | 121 | `.wiki-sync/` | 115 | 0 | 源 / 投影 |
| 27 | mvp_features_design.md | `docs/` | 93 | `.wiki-sync/` | 88 | 0 | 源 / 投影 |
| 28 | project_skeleton_plan.md | `docs/` | 111 | `.wiki-sync/` | 105 | 0 | 源 / 投影 |
| 29 | technology_selection.md | `docs/` | 96 | `.wiki-sync/` | 91 | 0 | 源 / 投影 |
| 30 | AIoT_IceMaker_Product_Definition.md | 根 `/` | 209 | `.wiki-sync/` | 203 | 0 | 源 / 投影 |
| 31 | AIoT_AI_Native_Product_Roadmap.md | `docs/product/` | 391 | `.wiki-sync/product/` | 385 | 0 | 源 / 投影 |
| 32 | AIoT_Admin_Backoffice_Roadmap.md | `docs/product/` | 118 | `.wiki-sync/product/` | 112 | 0 | 源 / 投影 |
| 33 | AIoT_Admin_Backoffice_Version_Iteration_Plan.md | `docs/product/` | 82 | `.wiki-sync/product/` | 76 | 0 | 源 / 投影 |
| 34 | AIoT_User_Account_System_Plan.md | `docs/product/` | 170 | `.wiki-sync/product/` | 164 | 0 | 源 / 投影 |

**实测汇总**：同名文件对 = **34**；干净投影 = 33；双份漂移 = **1**（`PROJECT_STATUS.md`）。

> 行数A − 行数B 的固定差（多为 6 行，个别 5 行）= 源端 YAML frontmatter 被 `strip_frontmatter` 剥离，属预期投影差，非漂移。
> `PROJECT_STATUS.md` 差 16 行且剥离后仍差 151 行 → 源与投影**内容级分叉**（见 §7）。

## 4. README / 状态类重复文件（5 个，wc -l 实测）

| 路径 | 行数 | 定位 | 判定 |
|---|---|---|---|
| `README.md`（根） | 198 | 项目战略 + 快速开始，主仓库唯一入口（L0） | 唯一入口 |
| `docs/README.md` | 107 | 文档总纲（分层 / 目录契约 / SSOT Map / 质量模型） | 文档域唯一总纲 |
| `docs/wiki/README.md` | 123 | Wiki 路线总入口（wiki-bound，源） | Wiki 源（→ `.wiki-sync` 未纳入 manifest） |
| `docs/PROJECT_STATUS.md` | 90 | 里程碑与人员分配总览（capability 门禁 status_file） | 源（与投影漂移） |
| `.wiki-sync/PROJECT_STATUS.md` | 74 | Wiki 镜像投影 | 投影（内容已超前于源，待重同步） |

## 5. 产品战略类文档索引（实测 14 份）

> 分类：**总纲**（唯一战略线路）| **支撑件**（总纲 `sub_sources` 引用的下级证据）| **历史归档**（只读，不新增口径）。

| # | 路径 | 行数 | 分层 | 判定 |
|---|---|---|---|---|
| 1 | `.agents/product-strategy.md` | 195 | 战略总纲 | **总纲（唯一）** |
| 2 | `.agents/product-marketing.md` | 241 | 市场与竞争战略 | 支撑件 |
| 3 | `docs/product/PRODUCT_STRATEGY_PRD.md` | 282 | 产品能力战略 PRD | 支撑件 |
| 4 | `.agents/product-metrics-card.md` | 169 | 商业漏斗度量卡 | 支撑件 |
| 5 | `docs/product/AIOT_PRODUCT_STRENGTH_ASSESSMENT.md` | 194 | 产品力评估 | 历史归档 |
| 6 | `docs/product/AIOT_PRODUCT_CAPABILITY_VALIDATION_PLAN.md` | 94 | 能力验证计划 | 历史归档 |
| 7 | `docs/product/AIOT_PRODUCT_LOGIC_ACCEPTANCE_AND_REMEDIATION.md` | 196 | 逻辑验收与整改 | 历史归档 |
| 8 | `docs/product/AIoT_AI_Native_Product_Roadmap.md` | 391 | AI-Native 产品路线 | 历史归档（wiki-bound，→ `.wiki-sync/product/`） |
| 9 | `docs/product/ADMIN_BACKOFFICE_EXECUTION_PLAN.md` | 64 | 后台执行计划 | 历史归档 |
| 10 | `docs/product/AIoT_Admin_Backoffice_Roadmap.md` | 118 | 后台路线 | 历史归档（wiki-bound） |
| 11 | `docs/product/AIoT_Admin_Backoffice_Version_Iteration_Plan.md` | 82 | 后台迭代计划 | 历史归档（wiki-bound） |
| 12 | `docs/product/AIoT_User_Account_System_Plan.md` | 170 | 账户体系计划 | 历史归档（wiki-bound） |
| 13 | `docs/product/PRD-agent-findings-triage-loop.md` | 195 | PRD 发现分诊闭环 | 历史归档 |
| 14 | `AIoT_IceMaker_Product_Definition.md`（根） | 209 | 产品定义 | 历史归档（wiki-bound，→ `.wiki-sync/`） |

> 统计口径：产品战略域 = `.agents/product-*.md`（3）+ `docs/product/*.md`（10）+ 根产品定义（1）= **14**。
> 备注：子审计给出的「13 份」与实测差 1（未计入 `docs/product/PRD-agent-findings-triage-loop.md`）；本表以实测为准。

## 6. 产品战略口径收敛结论（硬性）

- **唯一战略总纲** = `.agents/product-strategy.md`（frontmatter `sub_sources` 指向下列三件支撑件，口径以其为准）。
- **三个支撑件**：
  1. `.agents/product-marketing.md`（市场与竞争战略）
  2. `docs/product/PRODUCT_STRATEGY_PRD.md`（产品能力战略 PRD）
  3. `.agents/product-metrics-card.md`（商业漏斗度量卡）
- **其余产品类文档**（§5 表中第 5–14 项）标为「**历史归档**」——只读，不新增战略口径；如需修订口径，先变更总纲，再由总纲派生。
- 收敛规则：跨文档战略数字 / 结论一律以总纲（及三支撑件）为单一信源，其余文档只做投影，禁止第二口径。

## 7. 漂移清单（登记待处理，不自动修改）

| 对象 | 漂移证据 | 影响 | 建议动作 |
|---|---|---|---|
| `PROJECT_STATUS.md` | `sync_wiki.sh --check` 报 `[DIFF]`；剥离 frontmatter 后 `diff` 差 151 行；源端 frontmatter 标 `updated_at: 2026-09-09`，投影端正文基线 `2026-12-22` | 源稿落后于投影稿，源/project 状态口径分叉 | 需人工裁决以哪端为准后重同步（本任务不改内容，仅登记） |

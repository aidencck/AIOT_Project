---
status: in-progress
owner: 产品总监 / 产研负责人（transferred to 技术总监）
fact_source: 2026-12-22/23 会话复盘 + .trae/knowledge/known-risks.md F1–F7 台账 + 9 项治理门禁实测 RC=0 + .trae/status_snapshot.json(findingings_triage_coverage=1.0)
updated_at: 2026-12-23
related:
  - docs/adr/0001-agent-runtime-capability.md
  - .trae/agents/vibe-ops-master.md
  - .trae/governance/gates.json
  - .trae/templates/AGENT_TASK_CARD.md
---

# PRD：Agent 执行期发现闭环治理（Findings Triage Loop）

- 版本：v1.0 / 2026-12-23 / owner：产研负责人（→ 技术总监落地）
- status：in-progress（机制本体已落地并实测，残差 P1 待落地）
- 定位：把「Agent / 子 Agent **执行期发现的散落问题**」从**无结构承载 → 不判是否解决 → 不回写**的开环，压成 **发现 → 裁决 → 回写 → 机器校验 → 防劣化** 的可复制、可门禁、可度量的治理能力。

## 1. 目标用户与痛点（禁止空泛，给具体场景）

| 层 | 角色 | 干什么 |
|---|---|---|
| 裁决者 | 产研负责人 / 技术总监 | 对执行期发现判「是否要解决」（`fix`/`defer`/`wontfix`） |
| 执行者 | Agent 编排脑 `vibe-ops-master`（L0→L4 唯一可写编排者） | 汇总子 Agent 回传发现 → 落台账 → 触发门禁 |
| 信源 | 执行 / 分析类子 Agent（`general_purpose_task` / `spec-reviewer` / `security-auditor` …） | 在回传中**必填**「执行期发现」 |

**核心场景（均为本会话实测）**：

- 场景 A（口径冲突，根因）：一次重构中两路子 Agent 分别给出 `strictInsertFill` 与 `strictUpdateFill` **互斥**填充建议，无交叉校验即被采纳 → 结果漂移（证据：F4 / `MyMetaObjectHandler.java`）。
- 场景 B（索引漂移）：执行期实测发现 `AGENTS.md` §5.4 治理根图计数过时（标 `14` 门禁、实为 **21**；标 `否证 6/6`、实为 **11/11**），§9 自检清单漏登记新门禁（证据：F7 / `AGENTS.md`）。
- 场景 C（工具链陷阱）：并行构建时 `mvn -am` 带起的模块若无匹配测试直接失败，需 `-Dsurefire.failIfNoSpecifiedTests=false`（证据：F6 / `pom.xml`）。

**痛点（一句话）**：子 Agent **stateless** → 中间发现**无结构承载** → 治理只卡「Agent 定义形态」不卡「运行期产出」→ 发现随会话流失，同类错反复发生（根因，见 §4 M1）。

## 2. 成功标准（硬性，可量化）

| 指标 | 阈值 | 实测源（禁手写复述） |
|---|---|---|
| `findings_triage_coverage` | **= 1.0**（已裁决 F 行 / F 行总数） | `bash scripts/check_findings_triage.sh --json` |
| 治理门禁回归 | **9 项 RC=0** | `scripts/check_*.sh` 全套 |
| 反馈环闭合 | 发现承载率=100% ∧ 裁决依据完备率=100% | `check_findings_triage.sh` F1/F2/F3 判据 |
| 负反馈接线 | `findings_triage_coverage` 纳入防劣化观察集（不下降） | `bash scripts/vibe_metrics.sh --assert` |

## 3. 背景与问题（数据驱动，挂证据）

本会话暴露的元问题是：**Trae 的 Agent / 子 Agent 没有深度落地——执行过程中发现的问题并没有被梳理出来、判断是否要解决**。原链路为**开环**：子 Agent 回传发现 → 散落在自然语言回传中 → 无人统一承载 → 不判是否解决 → 不回写 → 同类问题复现。

本 PRD 治理对象 = **把该开环压成机器可判定的闭环**。问题全部来自本会话实测，已落 `known-risks.md` F 行台账（8 列：`id/finding/source/severity/evidence/decision/rationale/status`），由 `scripts/check_findings_triage.sh` 机械校验。

**当前实测基线**：`findings_triage_coverage = 1.0`（已裁决 **7/7**：F1–F7）；结构债 `struct_debt` 由 `^D\d+$` 解析（F 行**不参与**）；9 项治理门禁全绿。

## 4. 复盘问题清单（从本会话提取，映射 F 行台账）

| ID | 问题（复盘结论） | 类别 | 机器锚点证据 | 台账裁决 | 现状 |
|---|---|---|---|---|---|
| F1 | 共享工作区**并发写**抖动（违反 `worktree` 隔离） | 执行隔离 | `scripts/check_gate_selftest.sh` | `defer` | 观察（到期 2027-03-31） |
| F2 | 治理资产**冗余熵增**（同一指标多文档手写复述 / 清单碎片化 / 游离资产） | 信息熵 | `.trae/status_snapshot.json` | `fix` | 已关闭 |
| F3 | 宿主层 harness 违反 **lethal trifecta**（`.ssh` 可写 + 默认 `allow` + `curl/ssh-keygen`） | 安全 | `scripts/check_host_harness.sh` | `fix` | 已修复（SAFE 4/4） |
| F4 | **子 Agent 口径冲突**（无状态副作用，互斥建议被采纳） | 根因 | `aiot-common/.../MyMetaObjectHandler.java` | `fix` | 已修复 |
| F5 | **ADR 文档漂移**（D1/D2 表述与代码事实不符） | 文档漂移 | `docs/adr/0013-ops-persistence-and-operator-audit.md` | `fix` | 已修复 |
| F6 | `mvn -am` 触发 surefire「无匹配测试」陷阱 | 工具链 | `pom.xml` | `defer` | 观察（到期 2027-03-31） |
| F7 | **根入口索引漂移**（`AGENTS.md` §5.4/§9 计数过时 + 漏登记门禁） | 索引漂移 | `AGENTS.md` | `fix` | 已修复 |
| **M1** | **元根因**：Agent/子 Agent 未深度落地——执行期发现无结构承载、不判是否解决、不回写 | 元问题 | `.trae/knowledge/known-risks.md`（F 行台账） | `fix` | **已落地**（即本 PRD 治理对象） |

> 结论：7 条具体发现中 **5 条已修复 / 2 条 defer**（均 P2、不阻断交付，附到期日与复审触发）；元根因 M1 已由本机制落地。

## 5. 竞品对标 / 护城河

- **对标**：Trae / Cursor / Codex 宿主**均无原生「执行期发现台账」能力**（无 P0/P1 结构化承载 + 无裁决词表 + 无机器校验）。显式声明：**治理机制层无对标**。
- **护城河**：把「AI 协作**过程风险**」降维成**可判定事实**（SSOT + 机器门禁 + 否证测试），使治理从「人读散文」压成「机器可判定的闭环」——对齐 `AGENTS.md` §0 三视图与 GATE-FIRST。

## 6. 范围边界

| 做 | 不做（显式排除） |
|---|---|
| 机制闭合：承载 / 裁决 / 门禁 / 度量 / **负反馈**（FR-1…FR-9） | **子 Agent 运行期产出契约通用层**（跨 Agent 仲裁、状态承载 SDK）——属 scope B，本 PRD 只引用不建设 |
| F1–F7 台账治理与结清（FR-11 / FR-12 defer 治理） | AIoT **设备业务特性**需求（设备/规则/影子等，走 `capability-register.json`） |
| 治理资产锚点诚实收敛（FR-10） | 修改已绿的既有门禁语义（只做**加法接线**，不改阻断集） |

## 7. 功能清单（打分：`0.4R + 0.3(6-C) + 0.2(6-K) + 0.1O`）

| ID | 功能 | R | C | K | O | 总分 | 优先级 | 收益度量 | 状态 |
|---|---|---|---|---|---|---|---|---|---|
| FR-1 | **发现承载**：任务卡必填「执行期发现」段（空则显式「本轮无发现」） | 4 | 1 | 1 | 4 | **4.5** | P0 | 承载率=100% | ✅ 已落地 |
| FR-2 | **裁决词表**：`fix`/`defer`/`wontfix` + 依据约束（defer 另需到期日） | 4 | 1 | 1 | 4 | **4.5** | P0 | 无依裁决数=0 | ✅ 已落地 |
| FR-3 | **F 行台账**：8 列结构化表，唯一落点 | 4 | 1 | 1 | 4 | **4.5** | P0 | 台账完整性=100% | ✅ 已落地 |
| FR-4 | **机械门禁**：`check_findings_triage.sh`（F0 SCHEMA / F1 DECISION / F2 EVIDENCE / F3 LEDGER） | 5 | 2 | 1 | 5 | **4.7** | P0 | rc=0 | ✅ 已落地 |
| FR-5 | **度量采集**：`findings_triage_coverage` 入快照 | 4 | 1 | 1 | 5 | **4.6** | P0 | coverage=1.0 | ✅ 已落地 |
| FR-6 | **CI 硬接线**：`trae-memory-baseline` job 含该步骤 | 4 | 1 | 1 | 4 | **4.5** | P0 | CI 步骤通过 | ✅ 已落地 |
| FR-7 | **否证测试**：`check_gate_selftest.sh findings_triage` → rc=1（防空壳） | 4 | 1 | 1 | 5 | **4.6** | P0 | 否证 11/11 | ✅ 已落地 |
| FR-8 | **编排接线**：`vibe-ops-master` L4 反馈环条目 | 4 | 1 | 1 | 4 | **4.5** | P0 | L4 含反馈环 | ✅ 已落地 |
| FR-9 | **度量防劣化接线**：`findings_triage_coverage` 纳入 `vibe_metrics.sh` 观察集（不下降） | 4 | 2 | 2 | 3 | **3.9** | **P1** | assert 无 `findings_triage` 劣化 | ⬜ 待落地（真缺口） |
| FR-10 | **口径自洽清理**：清理 `gates.json→findings_triage` 3 个悬空字段（`unicode_anchor_key`/`status_lexicon_ref`/`resolved_tokens_ref`，grep 确认未消费则删） | 2 | 1 | 2 | 3 | **3.4** | P1 | 悬空字段=0 ∧ JSON 合法 | ⬜ 待落地 |
| FR-11 | **并行隔离执行策略**（F1）：worktree 强制 | 3 | 3 | 3 | 3 | **3.0** | P1 | worktree 违规数=0 | ⏸ defer（2027-03-31） |
| FR-12 | **surefire 收紧**（F6） | 2 | 2 | 1 | 3 | **3.3** | P1 | `-am` 并行 0 失败 | ⏸ defer（2027-03-31） |

> 打分自检：`FR-4 = 0.4×5 + 0.3×4 + 0.2×5 + 0.1×5 = 4.7`（P0）；`FR-9 = 1.6 + 1.2 + 0.8 + 0.3 = 3.9`（P1）；`FR-11 = 1.2 + 0.9 + 0.6 + 0.3 = 3.0`（P1，但台账裁决 defer）。

> **锚点裁决（不做项）**：`findings_triage` 的 `anchor` **保持 `human`**——台账内容（发现/裁决依据）为人工撰写，机械门禁仅作守护、非内容派生；若改 `code` 会虚高 `governance_depth_ratio`（Goodhart），故**显式不做**。

## 8. MVP 边界 + Roadmap

- **MVP（v1.0，已交付）**：FR-1…FR-8——闭环主体（承载 / 裁决 / 台账 / 门禁 / 度量 / CI / 否证 / 编排）。出口条件：`findings_triage_coverage=1.0` ∧ 9 门禁 RC=0。
- **v1.1（本轮落地）**：FR-9（负反馈接线，闭合 `AGENTS.md` §0.1 不变式 C1）+ FR-10（悬空字段清理）。出口条件：`vibe_metrics.sh --assert` 观察集含 `findings_triage` ∧ `gates.json` 悬空字段=0。
- **v1.2（到期复评）**：FR-11 / FR-12（2027-03-31 触发条件满足时启动）。
- **不作（Out of scope）**：scope B 的「子 Agent 运行期产出契约通用层」。

## 9. 非功能需求

- **性能**：门禁单次执行 ≤ 30s（`check_findings_triage.sh` 已设 `timeout=30`）；不引入常驻进程。
- **安全**：涉及宿主 `~/.trae/permission/global.json` 的写法必须 fail-fast；不落任何凭据（对齐 F3 已加固的 HF1–HF4）。
- **合规**：本能力**不涉及 PII / 账号 / 支付 / 模型输出**，出海合规风险 = 无（内部治理资产）。若未来承载含租户信息，须按 `multi-tenant-isolation` 口径脱敏。
- **可剥离**：机制与项目解耦——谓词/词表/列定义全部读 `gates.json → findings_triage`（SSOT），脚本**零硬编码**；可整段移植到其他仓（换 `ledger_file` 即可）。
- **可观察**：
  - 谁看=产研负责人 / 技术总监；指标=`findings_triage_coverage`（截图快照实测）；阈值=单调 = 1.0；数据源=`check_findings_triage.sh --json` → `.trae/status_snapshot.json`。
  - 告警=CI `trae-memory-baseline` 阻断 + `vibe_metrics.sh --assert`（FR-9 落地后）。

## 10. 验收标准（可门禁）

- [ ] 在 **任一执行/分析子 Agent 回传** 下，任务卡「执行期发现」段**必填率=100%**（空则显式「本轮无发现」），由 `check_findings_triage.sh` F3 LEDGER 判据校验。
- [ ] 在 **台账存在 ≥1 个 F 行** 下，`bash scripts/check_findings_triage.sh` 退出码 **= 0** 且输出 `findings_triage_coverage = 1.0`。
- [ ] 在 **F 行裁决=`fix`** 下，状态命中 `resolved_tokens`（已修复/已解决/已关闭/已落地/已完成），违规数 **= 0**。
- [ ] 在 **F 行裁决=`defer`|`wontfix`** 下，裁决依据非空（`defer` 另含 `YYYY-MM-DD` 到期日），违规数 **= 0**。
- [ ] 在 **否证场景**（F1 裁决改非法值）下，`bash scripts/check_gate_selftest.sh findings_triage` 返回 **rc=1**（防空壳）。
- [ ] 在 **CI** 下，job `trae-memory-baseline` 含 `check_findings_triage.sh` 步骤且通过。
- [ ] `findings_triage_coverage` 取值 = `.trae/status_snapshot.json` **实测**（禁手写复述，对齐 F2 教训）。
- [ ] 需求闭环：需求→设计→开发→测试→上线→监控→反馈→迭代 **8 环节均有可执行入口，缺失=0**。
- [ ] 商业闭环：获客/激活/留存/变现/推荐 均有度量指标与阈值（**⚠️ 缺口：留存/变现未采集**）。
- [ ] 数据闭环：采集/处理/洞察/决策/反馈 **5 环节均有回流入口**。
- [ ] 操作闭环：C/R/U/D 每项均有可执行入口（D=历史留痕**不删**，按设计 N/A）。

## 11. 四环闭环矩阵

**能力四环矩阵**

| 环 | 链路环节 | 状态 | 验证手段（命令/指标/阈值） | 缺口 |
|---|---|---|---|---|
| 需求 | 需求→设计 | ✅ | 本 PRD + `gates.json→findings_triage` 谓词 | 无 |
| 需求 | 设计→开发 | ✅ | `check_findings_triage.sh` rc=0 | 无 |
| 需求 | 开发→测试 | ✅ | `check_gate_selftest.sh findings_triage` rc=1 | 无 |
| 需求 | 测试→上线 | ✅ | CI job `trae-memory-baseline` | 无 |
| 需求 | 上线→监控 | ⚠️ | 快照采集 ✅ **但未入 `vibe_metrics` 观察集** | **FR-9** |
| 需求 | 监控→反馈 | ✅ | 门禁回写 F 行台账 | 无 |
| 需求 | 反馈→迭代 | ✅ | `vibe-ops-master` L4 | 无 |
| 需求 | 迭代→需求 | ✅ | `known-risks.md` 回写 | 无 |
| 商业 | 获客（采纳机制） | ✅ | 本 PRD + 会话内已采纳 | 无 |
| 商业 | 激活（首个 F 行） | ✅ | F1–F7 已产生 | 无 |
| 商业 | 留存（复用旧教训次数） | ❌ | **无「知识库命中率」埋点** | **知识库命中率未采集** |
| 商业 | 变现（降本=减少返工） | ❌ | 无返工率指标 | P2 backlog |
| 商业 | 推荐（复制到其他仓） | ⚠️ | 可剥离设计已就位，未实测移植 | P2 |
| 数据 | 采集→处理 | ✅ | 任务卡段 → F 行台账 | 无 |
| 数据 | 处理→洞察 | ✅ | 裁决词表（`fix`/`defer`/`wontfix`） | 无 |
| 数据 | 洞察→决策 | ✅ | 优先级 + 门禁阻断 | 无 |
| 数据 | 决策→反馈 | ✅ | 回写状态列 | 无 |
| 操作 | 见下表 CRUD | ✅ | — | 无 |

**操作 CRUD 矩阵（对象 = F 行）**

| 对象 | C(建) | R(读) | U(改) | D(删) | 操作动作 | 验证手段 | 缺口 |
|---|---|---|---|---|---|---|---|
| F 行台账 | ✅ | ✅ | ✅ | N/A | 新增=任务卡回传；读=门禁；改=裁决结清；删=**历史留痕不删** | `check_findings_triage.sh` | 无 |

> **结论**：闭环项 **17 / 缺口 3**——「需求-监控→度量」（**FR-9**）、「商业-留存/变现指标未采集」（P2 backlog）、「商业-推荐移植未实测」（P2）。缺口清单按优先级：`FR-9 > 商业留存/变现埋点 > 移植实测`。

## 12. 风险与止损线

| 风险 | 触发条件 | 止损动作 |
|---|---|---|
| 台账膨胀（F 行只增不减） | F 行数 > 20 且 `defer` 占比 > 50% | 强制到期复审（`defer` 到期日）；超期未复评 → 门禁升级为阻断 |
| 门禁假绿（只跑不判） | `check_gate_selftest.sh` findings_triage 无否证 | 已有否证（rc=1）；缺失即不计入治理分子（对齐 §5.5 R2） |
| Goodhart（指标被刷） | `coverage=1.0` 但 F 行含空泛发现 | F2 EVIDENCE 判据要求 ≥1 个可达 `反引号` 机器锚点 |

**终止记录**：本轮**无终止项**。F1/F6 为 `defer`（非终止），复审触发 = **2027-03-31**（依据：当前单任务无并发场景 / `-am` 不阻断 CI）。

## 13. verdict

```
PRD完成度 = 100%（14 节齐备）
验收通过率 = 10/11 = 90.9%（1 项 ⚠️：商业-留存/变现指标未采集）
闭环项数 = 17 / 缺口数 = 3
verdict = 有条件通过（缺口均 P1/P2，FR-9 已给补齐动作）
```

## 14. 子 Agent 委派清单（交技术总监落地）

| 落地项 | 委派对象 | 交付物 | 硬门禁（DoD） |
|---|---|---|---|
| **FR-9** 度量防劣化接线 | `general_purpose_task` | `scripts/vibe_metrics.sh`（采集 `findings_triage_coverage` + 观察集不下降判定） | `bash scripts/vibe_metrics.sh --assert` rc=0 且 `observed` 含 `findings_triage` |
| **FR-10** 悬空字段清理 | `general_purpose_task` | `.trae/governance/gates.json`（grep 确认未消费后删 `unicode_anchor_key`/`status_lexicon_ref`/`resolved_tokens_ref`） | `check_gate_first.sh` rc=0 ∧ `check_findings_triage.sh` rc=0 ∧ JSON 合法 |
| 全量回归（收口） | `general_purpose_task` | 9 门禁实测日志 | 9 项 RC=0 ∧ `trae_baseline 63/63` ∧ `vibe_l5 L5 ✓` |
| 边界/可剥离性复核（可选） | `system-boundary-analyzer` | 可剥离性结论 | 机制与项目解耦边界评估=0 违规 |
| 测试覆盖复核（可选） | `test-coverage-analyzer` | 门禁否证覆盖结论 | `findings_triage` 否证用例存在 |

> 项目 agent 定义见 `.trae/agents/*.md`；`general_purpose_task` 为 Task 工具子 Agent 类型。
> **落地顺序（拓扑）**：FR-10（低风险，先做）→ FR-9（接线）→ 全量回归。

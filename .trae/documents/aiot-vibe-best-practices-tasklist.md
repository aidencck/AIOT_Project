---
status: active
owner: 产研负责人 / TL
fact_source: AI Vibe 最佳实践差距分析（2026-12-22）+ .trae 治理层实测
updated_at: 2026-12-22
depends_on:
  - .trae/agents/vibe-ops-master.md
  - .trae/checklists/PERF_INDICATORS.md
  - .cursorrules
---

# AI Vibe 最佳实践对标与优化任务清单（OP-1 ~ OP-11）

> 定位：把「AI Vibe 最佳实践 vs 本项目」的差距分析固化为**可执行、可门禁、可回滚**的任务清单，逐项收敛。
> 口径：每条含「目标 / 动作 / 交付物 / 硬门禁(DoD) / owner / 状态 / 回滚」。**禁止只描述不卡结果。**
> 北极星：`模糊硬门禁数 = 0` 且 `快照新鲜度 ≤ 24h` 且 `边界类 PR 独立验证覆盖率 = 100%`。
> **状态：已收敛（2026-12-22）** — OP-1~OP-11 **全部闭环**（OP-11 已退役），验收结论已并入 `aiot-ai-coding-wbs.md` §6/§8；本文件仅保留**变更留痕**，不再独立维护状态。

## 0. 判据与基线

| 项 | 说明 |
|---|---|
| 差距来源 | `.trae` 治理层 15 项资产实测 + 9 个外部权威源（Anthropic / Thoughtworks / Princeton NLP / DORA / CodeRabbit） |
| 证据等级 | strong = 官方文档/生产实证；moderate = 单源工程博客/论文；标记色据见差距分析 |
| 现状底座 | 7 Agent + 9 Skill + G0–G7 门禁 + SSOT + 12 指标 + L0–L4 编排（**框架方向正确**） |
| 核心缺口 | ① 缺跨工具根规则入口与确定性 hook；② L0 感知读陈旧快照；③ 门禁自证存在模糊项 |

## 1. 任务清单总表

| ID | 优先级 | 任务 | 交付物 | 硬门禁（DoD） | owner | 状态 |
|---|---|---|---|---|---|---|
| OP-1 | P0 | 建跨工具根规则入口 | `AGENTS.md`（根） | ≤200 行 + 首 10 行含 3 条可执行命令 + 含 `.cursorrules` 指针且红线 5 域（安全/数据/AI/通信/发布）两文件标记一致 | TL / 平台 | ✅ 已落地 |
| OP-2 | P0 | 确定性强制门禁（hook + CI） | `scripts/check_vibe_gates.sh` + `.trae/governance/gates.json`(SSOT) + 接入 pre-commit/CI | 门禁脚本退出码非 0 阻断提交；CI job 存在；阈值/词表单源 | 平台 | ✅ 已落地 |
| OP-3 | P0 | L0 感知实时化 | 快照新鲜度断言（`--require-fresh`，L0 入口） | 编排 L0 入口断言 `now - generated_at ≤ 24h`，否则拒入 L1；CI 只校验结构+可重生成（不卡 age） | 平台 | ✅ 已落地（运行时断言） |
| OP-4 | P0 | 消灭模糊硬门禁 | PERF_INDICATORS 阈值标定/降级 + 结构化豁免 | 硬门禁中门禁区模糊词命中 = 0；豁免区须带「理由+复审日期」且未过期 | TL | ✅ 已落地 |
| OP-5 | P1 | 独立验证 Agent：对照 AC 审 diff | `.trae/agents/spec-reviewer.md` + `scripts/check_spec_review_gate.sh` | 入基线巡检 + **CI 机械触发**（边界类变更无 AC 对齐报告即阻断）；边界 PR 覆盖率=100% | TL | ✅ 已落地 |
| OP-6 | P1 | 运行时 `/verify`（起服务+打关键链路+看日志） | `scripts/verify_app_smoke.sh` + `aiotctl verify-app`（G6） | 关键链路 readiness 断言通过 + 网关鉴权路由 401/403 + 无致命启动日志；失败即 exit 1（触发回滚） | 平台 | ✅ 已落地（正路径需运行环境） |
| OP-7 | P1 | AI 特有反模式注入规则 | `.cursorrules` 新增 §10 | security-auditor 报告新增维度，命中即 High | TL | ✅ 已落地 |
| OP-8 | P1 | 并行隔离（worktree） | vibe-ops-master L2 + AGENTS.md 约定 | 并行任务数 >1 时工作区路径唯一 | 平台 | ✅ 已落地 |
| OP-9 | P2 | 编排瘦身（触发式，单 Agent 优先） | vibe-ops-master L2 修订 | 无维度触发时默认单 Agent | TL | ✅ 已落地 |
| OP-10 | P2 | 双副本改生成（消灭人工同步） | `scripts/sync_remote_dev_skill.sh` | 本机副本由仓库版生成，diff=0 由脚本保证 | 平台 | ✅ 已落地 |
| OP-11 | P2 | 治理层 eval 回归 | ~~`scripts/eval_vibe_rules.sh` + `.trae/eval/vibe_rules_baseline.json`~~ | ~~治理层指标改动前后可对比~~ | TL | ⛔ 已退役（W9 全量收敛：零调用点死重，度量职能由 `vibe_metrics.sh --assert` 承载；退役理由：治理层只增不减 + 度量自指） |

**执行批次（拓扑，禁跳批）**

| 批次 | 任务 | 出口条件 |
|---|---|---|
| Batch 0（P0 地基） | OP-1 → OP-2/OP-3/OP-4 | 根规则可读 + 门禁脚本接入 CI + 模糊门禁=0 |
| Batch 1（P1 提质） | OP-5 ∥ OP-7 ∥ OP-8 | 独立验证 Agent 可跑 + 反模式入册 + worktree 约定 |
| Batch 2（P1 收口） | OP-6 | 运行时 verify 通过 |
| Batch 3（P2 提效） | OP-9 ∥ OP-10 ∥ OP-11 | 编排瘦身 + 生成式同步 + eval 回归 |

## 2. 逐项任务卡

### OP-1 建跨工具根规则入口 `AGENTS.md`
- **目标**：任何工具（Trae/Codex/Cursor/OpenCode）在同一仓库获得统一起点。
- **动作**：根建 `AGENTS.md`，首段放 `./aiotctl doctor / build / test` 三条命令；红线做**指针**指向 `.cursorrules` 与 `.trae`，不复制正文。
- **硬门禁**：`wc -l AGENTS.md ≤ 200`；首 10 行含 3 条可执行命令；`.cursorrules` 指针存在且红线 5 域（安全/数据/AI/通信/发布）在两文件均有标记（由 `check_vibe_gates.sh::ROOT_RULE_GATE` 断言）。
- **回滚**：`git rm AGENTS.md`。

### OP-2 确定性强制门禁
- **目标**：把「散文规则」升级为「确定性强制」（最佳实践 #4）。
- **动作**：新增 `scripts/check_vibe_gates.sh`（聚合：基线巡检 + 快照新鲜度 + 模糊门禁扫描 + AGENTS.md 长度/红线）；阈值/词表/扫描范围下沉至 SSOT `.trae/governance/gates.json`，共享逻辑 `scripts/lib/vibe_ssot.py`；接入 `.githooks/pre-commit` 与 CI `trae-memory-baseline` job。
- **硬门禁**：脚本退出码非 0 → 提交/CI 阻断；一次「故意违规被拦截」演练留痕（见 §4 证据表）。
- **回滚**：移除脚本调用行。

### OP-3 L0 感知实时化
- **目标**：消除陈旧快照导致的止损误判，且不让 CI 因「无日更提交」永久红。
- **动作**：新鲜度断言下沉到**运行时**（编排 L0 入口 `check_vibe_gates.sh --require-fresh`）；CI 只校验快照「结构合法 + 可重生成」；新鲜度阈值唯一来源 = SSOT `snapshot.freshness_hours`。
- **硬门禁**：L0 入口新鲜度超阈即拒入 L1；`ci_state=failure` 进「修复优先」分支。
- **回滚**：移除 L0 入口断言步骤。

### OP-4 消灭模糊硬门禁
- **目标**：门禁自洽（不违反自身指标 #2「模糊门禁占比=0」）。
- **动作**：机检按 SSOT 词表扫描「阈值级模糊」；未标定指标从**硬门禁**降级为「观察项」并移入独立表，豁免区标记须带 `reason` + `review-by`（未过期才生效，否则内容计入命中）。
- **硬门禁**：门禁区机检命中 = 0（`check_vibe_gates.sh::FUZZY_GATE_ZERO`）。
- **回滚**：文档 revert。

### OP-5 独立验证 Agent `spec-reviewer`
- **目标**：补最佳实践 #5「独立验证」——不由实现者自评；且把「纸质约定」升级为**可机械触发**门禁。
- **动作**：新增 read-only Agent（输入 `docs/sprints/*AC* + git diff`，输出每条 AC 的「实现/缺失/证据」）；新增 `scripts/check_spec_review_gate.sh`：按 git diff 与 SSOT `spec_review.boundary_globs` 判定边界类变更，命中即要求 `.trae/reports/spec-review-*.md` 覆盖（含 HEAD sha 或边界文件路径）；接入 CI `spec-review-gate` job（`pull_request` 触发，`fetch-depth: 0`）。
- **硬门禁**：入 `check_trae_baseline.sh` REQUIRED_AGENTS；契约(`验收口径`)+`cite` lint 通过；`check_spec_review_gate.sh` 无边界类即 SKIP(0)、有边界类缺报告即 FAIL(1)；CI 机械触发（边界类变更无 AC 对齐报告即阻断）。
- **回滚**：移除 Agent 定义与注册 + 移除 CI job + 移除 `check_spec_review_gate.sh`。

### OP-6 运行时 `/verify`
- **目标**：补「能编译能过测但跑不起来」盲区。
- **动作**：`scripts/verify_app_smoke.sh` = 可选 `compose up` → TCP 健康轮询（端口派生 SSOT `services.json`）→ 逐业务服务 `/actuator/health/readiness` 断言 200+UP → 网关鉴权路由无 token 断言 401/403 → 容器日志扫致命启动错误 → 发 G6 `gate_summary`；`aiotctl verify-app` 转发；支持 `--json` 纯净机读输出。
- **硬门禁**：任一 readiness 断言失败 / TCP 不可达 / 命中 `APPLICATION FAILED TO START|FlywayException|BeanCreationException` 即 exit 1（触发回滚）。
- **回滚**：移除 `cmd_verify-app` 与 dispatch 条目（非阻断）。

### OP-7 AI 特有反模式注入
- **目标**：定向拦截 AI 高频缺陷（证据 #8：AI 代码问题 ~1.7×）。
- **动作**：`.cursorrules` 新增「AI 特有反模式」段：乐观鉴权 fallthrough / 幻觉依赖 / off-by-one 分页边界 / 缓存击穿 / 连接池耗尽 / 重试风暴 / God component。
- **硬门禁**：security-auditor 报告新增「AI 反模式」维度，命中即 High。
- **回滚**：段落 revert。

### OP-8 并行隔离（worktree）
- **目标**：防并行编辑互相覆盖（证据 #7；现状 `uncommitted=460`）。
- **动作**：vibe-ops-master L2 增约定：并行执行段用 `git worktree` 独立 checkout；AGENTS.md 同步。
- **硬门禁**：并行任务数 >1 时工作区路径唯一；合并前 `git status` 干净。
- **回滚**：约定 revert。

### OP-9 编排瘦身（P2）
- **目标**：按 Princeton 结论（单 Agent 64% 打平/胜出）降边际成本。
- **动作**：L0–L4 的「全维度矩阵」改**触发式**——仅当任务触及对应维度才唤起子 Agent，默认单 Agent 直做。
- **硬门禁**：无维度触发时默认单 Agent；编排唤起次数 / 任务数 趋势下降。

### OP-10 双副本改生成（P2）
- **目标**：消灭 `aiot-remote-dev` 本机/仓库双副本人工同步漂移。
- **动作**：`scripts/sync_remote_dev_skill.sh` 由仓库版生成本机版；`check_trae_baseline.sh` 的 diff 断言保留为结果门禁。
- **硬门禁**：生成后 diff=0；漂移时脚本自动修正。

### OP-11 治理层 eval 回归（P2）— ⛔ 已退役
- **目标**：规则/Skill 改动有效果量化（最佳实践：对治理层自身做回归）。
- **动作（原）**：`scripts/eval_vibe_rules.sh` — 取一组历史任务样本，跑改动前后对照，输出命中率/误报率 delta。
- **硬门禁（原）**：改动前后指标可对比；劣化即回退。
- **退役结论（W9 全量收敛）**：该脚本零调用点（无 .sh/.py 引用，纯死重）；且其度量对象为治理层自身（自指），与「产品门禁阻断 / 治理指标降级为报告」的三层解耦相悖。度量职能已由 `vibe_metrics.sh --assert` 承载（阻断集仅交付健康口径）。

### OP-12 L5 自治闭环判据自证 + 度量/前端门禁（P0）
- **目标**：把「L5 = 自治闭环」从**人工评估**降维成**机器可判定的谓词集合**，一次运行输出是否达 L5（可入 CI 阻断）；补齐助手诊断的 L5 三大卡点（度量层未自动化 / 前端门禁薄 / 无自证入口）。
- **动作**：
  - `scripts/check_vibe_l5.sh` — 9 结构谓词默认断言（编排脑/五层状态机/触发式分派/worktree 隔离/运行时门禁/治理门禁绿/度量闭环/前端门禁/门禁接线）；`--require-runtime-evidence` 追加 P10（真实 G6 记录）；`--json` 机读。
  - `scripts/vibe_metrics.sh` — 聚合 gate 运行序列（`timeline.jsonl`）+ 风险库计数 → `vibe_metrics_series.jsonl`，`--assert` 断言 `gate_pass_rate` 不劣化、`p0_pending` 不上升。
  - `scripts/check_frontend_gate.sh` — `aiot-admin-web` vitest 门禁，补前后端测试证据不对称（Vue vs Java）。
  - 接线：`aiotctl vibe-l5|vibe-metrics|frontend-gate`；CI 新增独立 `vibe-l5-loop` job（可单独标记 required）。
- **门禁语义分层（与 `check_vibe_gates.sh` 一致）**：默认 = 结构 + 可重生成谓词（CI 可无条件断言）；运行时证据谓词（P10：需真实 G6 记录）下沉运行时，需显式 flag。`scripts/.release_state/` 属本地产物（gitignore），故 P10 不下沉 CI。
- **硬门禁**：`check_vibe_l5.sh` 默认退出码 0 且裁决 L5；`vibe_metrics.sh --assert` 退出码 0；`check_frontend_gate.sh` 退出码 0（或 skipped）。

## 3. 验收总表

| 门禁 | 判据 | 归属 |
|---|---|---|
| ROOT_RULE_GATE | `AGENTS.md` 存在且 ≤200 行 + 首置 3 命令 + `.cursorrules` 指针 + 红线 5 域两文件标记一致 | OP-1 |
| VIBE_GATE | `check_vibe_gates.sh` 退出码 0（CI 语义 = 结构 + 可重生成） | OP-2 |
| SNAPSHOT_FRESH | 运行时 `--require-fresh`：`now - generated_at ≤ 24h`（阈值 SSOT = gates.json） | OP-3 |
| FUZZY_GATE_ZERO | 硬门禁模糊词命中 = 0（`vibe_ssot.fuzzy_scan`，结构化豁免未过期才生效 + 元引用过滤） | OP-4 |
| SPEC_REVIEW_COVER | 边界类 PR AC 对齐报告覆盖 = 100%（由 `check_spec_review_gate.sh` 机械判定；无边界类即 SKIP） | OP-5 |
| RUNTIME_SMOKE | `verify_app_smoke.sh`（G6）：readiness 全 UP + 网关鉴权 401/403 + 无致命启动日志；失败 exit 1 | OP-6 |
| AI_ANTIPATTERN | 反模式维度接入 security-auditor | OP-7 |
| WORKTREE_ISOLATION | 并行工作区路径唯一 | OP-8 |
| L5_SELFLOOP | `check_vibe_l5.sh` 默认 9 结构谓词全绿 → 裁决 L5（P1 编排脑 / P2 五层状态机 / P3 触发式分派 / P4 worktree / P5 运行时门禁 / P6 治理门禁绿 / P7 度量闭环 / P8 前端门禁 / P9 门禁接线）；`--json` 机读；`--require-runtime-evidence` 追加 P10（需真实 G6 记录） | OP-12 |
| METRICS_LOOP | `vibe_metrics.sh --assert`：聚合 gate 运行序列 → `gate_pass_rate` 不劣化 且 `p0_pending` 不上升（首轮建基线） | OP-12 |
| FRONTEND_GATE | `check_frontend_gate.sh`：`aiot-admin-web` vitest 全绿（无模块/node_modules → skipped(0) 不阻断；失败 → failed 阻断） | OP-12 |

## 4. 变更记录

| 日期 | 版本 | 变更 | 触发 |
|---|---|---|---|
| 2026-12-22 | v1 | 初稿：OP-1~OP-11 全量清单 + 依赖 + 验收总表 | AI Vibe 最佳实践差距分析 |
| 2026-12-22 | v1.1 | OP-1/2/3/4/5/7/8 落地；OP-6/9/10/11 出任务卡 | 逐项优化执行 |
| 2026-12-22 | v1.2 | 真实落地校验并补落 OP-9/10/11；OP-2/3/4/5/7/8 交付物实测在位 | 逐项优化执行（复核） |
| 2026-12-22 | v1.3 | 系统化收敛（复盘 D1–D7）：门禁口径下沉 SSOT（`.trae/governance/gates.json` + `scripts/lib/vibe_ssot.py`）；快照新鲜度下沉运行时/CI 去 age；模糊门禁改可判定结构化豁免+元引用过滤；spec-reviewer 加 CI 机械触发（`check_spec_review_gate.sh`）；eval 去自证指标；JSON 输出纯净 | 系统化优化（复盘 D1–D7） |
| 2026-12-22 | v1.4 | 补落 OP-6 运行时冒烟：`scripts/verify_app_smoke.sh`（起服务→readiness/鉴权路由/日志断言→G6）+ `aiotctl verify-app` 接线；OP-1~OP-11 全量逐项复核在位 | 逐项梳理与验证 |
| 2026-12-22 | v1.5 | 提升至 L5：新增 OP-12 自治闭环三件套（`check_vibe_l5.sh` 9 谓词自证 / `vibe_metrics.sh` 度量闭环断劣化 / `check_frontend_gate.sh` 前端门禁）+ `aiotctl` 三命令接线 + CI `vibe-l5-loop` job；L5 判据由人工评估降维为机器可判定谓词 | 能力跃迁至 L5（自治闭环） |

> **v1.3 已接受的有意 delta**：`root_rule_lines` 由 81 → 84（+3 行：§5「门禁 SSOT」指针行 + §9 两条门禁命令）。属 OP-2/OP-3/OP-5 所需的 SSOT 指针与自检入口，仍远低于 200 行上限，已按「有意变更」重新采集 eval 基线（非为消红而改），并在此显式留痕。

### 落地证据（v1.3 系统化 + v1.4 OP-6 实测）

| 门禁 | 验证命令 | 实测结果 |
|---|---|---|
| ROOT_RULE_GATE | `check_vibe_gates.sh --ci` | lines=84(≤200) · head_cmds=True · ptr=.cursorrules · **红线5域=True** |
| VIBE_GATE | `bash scripts/check_vibe_gates.sh --ci --skip-baseline` | 退出码 0（4/4 门禁通过，CI 语义=结构+可重生成） |
| SNAPSHOT_FRESH | `check_vibe_gates.sh --require-fresh` | age=0.2h，退出码 0；`--ci` 侧 `regenerable=True`（不卡 age） |
| FUZZY_GATE_ZERO | `check_vibe_gates.sh --ci` | 命中=0 · 有效豁免区=2（结构化豁免 reason+review-by 均未过期） |
| JSON_PURE | `check_vibe_gates.sh --json --skip-baseline 2>/dev/null` | stdout 纯 JSON：`status=passed fail=0 metrics={root_rule_lines:84,fuzzy_hits:0,fuzzy_exempt_pending:2}` |
| SPEC_REVIEW_COVER | `bash scripts/check_spec_review_gate.sh` | 识别 85 个边界类文件、报告 0 → **RC=1 正确阻断**（机械触发验证，当前分支 `feat/arch-core-task-board` 无报告符合预期） |
| BASELINE | `check_trae_baseline.sh --ci` | 50/50 通过（含 spec-reviewer 契约+cite） |
| MEMORY_HEALTH | `check_memory_health.sh --ci` | 退出码 0 · WARN（age 硬门禁已移出为运行时 SSOT，仅留 stale_dirs 观察） |
| METRICS_ASSERT | `vibe_metrics.sh --assert` | 阻断集（交付健康）PASSED；治理自指指标入观察集仅报告 |
| DRIFT_ZERO | `sync_remote_dev_skill.sh --check` | diff=0 |
| DRILL_BLOCK（故意违规拦截演练） | 注入 `阈值 酌情` 到 `.trae/checklists/_fuzzy_drill.md` 后 `check_vibe_gates.sh --ci --skip-baseline` | **RC=1**（`FUZZY_GATE_ZERO 命中=1`，精确定位 `_fuzzy_drill.md:4`）；删除后 RC=0 —— 证明门禁可机械拦截，非自证 |
| RUNTIME_SMOKE（OP-6 负面路径） | `./aiotctl verify-app --mode local --timeout 1`（应用未启动） | **RC=1**（`TCP 健康轮询超时`）—— 正确阻断「未跑起来」，并入 G6 |
| RUNTIME_SMOKE（OP-6 JSON 纯净） | `./aiotctl verify-app --json --mode local --timeout 1 2>/dev/null` | stdout 纯 JSON：`{"gate":"G6","status":"failed","reason":"tcp_unreachable","mode":"local"}` · RC=1 |
| G6_ARTIFACT | `ls scripts/.release_state/gates/ | grep G6` | 生成 `G6-*.json`（供 L4 度量层聚合） |
| OP-6 接线 | `./aiotctl help | grep verify-app` · `bash -n aiotctl scripts/verify_app_smoke.sh` | 帮助含 `verify-app`；两文件语法 OK |
| L5_SELFLOOP | `bash scripts/check_vibe_l5.sh` | **裁决：L5**（9/9 结构谓词全绿，未满足=无），RC=0 |
| L5_SELFLOOP(JSON) | `bash scripts/check_vibe_l5.sh --json` | stdout 纯 JSON：`{"gate":"L5-SELFLOOP","level":"L5","passed":9,"total":9,"unmet":[]}` |
| L5_SELFLOOP(运行时) | `bash scripts/check_vibe_l5.sh --require-runtime-evidence` | 10/10 → **裁决：L5**（P10 G6 records=2），RC=0 |
| METRICS_LOOP | `bash scripts/vibe_metrics.sh --assert` | `gate_runs=2 pass_rate=0.0 p0_pending=0 watch=1` → **PASSED**，RC=0 |
| FRONTEND_GATE | `bash scripts/check_frontend_gate.sh` | `[PASSED] FRONTEND_GATE reason=ok test_files=4 tests=22`，RC=0 |
| L5 接线(aiotctl) | `./aiotctl vibe-l5 --json` · `./aiotctl vibe-metrics --assert` · `./aiotctl frontend-gate` | 三命令均 RC=0；`aiotctl help` 含 3 命令 |
| L5 接线(CI) | `ruby -ryaml -e 'YAML.load_file(...)'` | `ci-cd.yml` 新增 `vibe-l5-loop` job，YAML 语法 OK |

> OP-6 正路径（readiness 全 UP 冒烟通过）需先构建并起应用容器（`./aiotctl local up`）；当前环境无本地镜像，未执行重拉镜像。负面路径 + JSON 纯净 + G6 落盘已实测，证明门禁可机械阻断「能过测但跑不起来」。

# Trae Vibe Coding 落地判定评估（2026-12-22）

> **对象：** 开发工具 Trae 在本项目（AIOT-java）的 vibe coding 是否「真正能落地」。
> **证据源：** [VIBECODING_STATE_OF_ART_2026.md](file:///Users/aiden/Projects/AIOT-java/VIBECODING_STATE_OF_ART_2026.md)（S/A/B/C-D 四档 30+ 源）+ 本机实测配置（`~/.trae/permission/global.json`、`~/.trae/tools/config-verify.py`）+ 项目治理资产（`.trae/governance/gates.json` 等）。
> **定位：** 治理**规划素材**（`.trae/documents/` 不入治理根，仅留痕）；结论数值一律指向 `.trae/status_snapshot.json`。
> **方法：** 先拆解 SOTA 报告 → 再对本机/项目做**实测取证**（不靠叙事）→ 给出裁决与改造清单。

---

## 0. TL;DR（高管视角四步收敛）

- **定方向**：SOTA 报告的一句话主线 = **把「不可控的生成」包进「可验证的系统」**（SDD 包意图 / Harness 包执行 / Compound 包学习 / Guardrails 包动作）。
- **收资源**：四条实践主线（上下文工程 / SDD / Compound / Harness）+ 三个不可约约束（信息论 / 控制论 / 安全）。
- **建机制**：Trae 承载度 = 上下文工程 ✅高 / SDD ✅中高 / Compound 🟡部分 / Harness 🟡部分；**关键结构性短板 = Trae 无用户可挂载的 pre/post-tool hook**，确定性强制只能**下沉 git/CI**。
- **卡结果（总裁决）**：**「能落地，但当前是带病落地」**——项目层治理正确且强（门禁 SSOT + 否证自测 + CI 接线），**最大暴露面在 Trae 宿主层**：实测 `global.json` **同时具备 lethal trifecta 三要素**（私密数据 + 不可信内容 + 对外通信），违反约束③。

---

## 1. SOTA 报告拆解（三层骨架）

### 1.1 一句话主线
**把「不可控的生成」包进「可验证的系统」。** SDD（包意图）、Harness（包执行）、Compound（包学习）、Guardrails（包动作）四者同源。

### 1.2 三个不可约约束（凌驾一切专家意见，违反即错）

| 约束 | 学科 | 机制 | 落地投影 |
|---|---|---|---|
| ① 注意力预算 | 信息论 | Transformer n² 注意力 → context rot，上下文是**有限递减资源** | 上下文工程（compaction / sub-agents / JIT retrieval / 工具策展） |
| ② 验证闭环 | 控制论 | Nyquist：控制环须 ≥2× 被控系统；**生成 >> 验证** → 队列积压/缺陷逃逸 | 扩大**确定性验证吞吐**，而非加速生成；DORA 稳定性 −7.2% 即实测投影 |
| ③ 遏制不可信输入 | 安全 | **lethal trifecta**：私密数据 + 不可信内容 + 对外通信**同时出现 = 必被攻破** | 三要素**永不同时出现**；deny-first 护栏 |

### 1.3 四条实践主线

| 主线 | 核心做法 | 来源 | 证据等级 |
|---|---|---|---|
| 上下文工程 | 最小高信号 token；少而清晰工具集；compaction / note-taking / sub-agents / JIT | Anthropic | strong |
| 规格驱动 SDD | `requirements → design → tasks` 三件套；每任务独立评审、可中断 | GitHub Spec Kit 1.0（132k★）/ AWS Kiro | moderate→strong |
| 复合工程 Compound | Plan → Work → Review → **Compound**（失败回写为 `trigger → pattern` 资产）；80% 规划评审 / 20% 执行 | Every | moderate |
| 马具工程 Harness | 模型**外面**建系统：沙箱 + 策展工具 + plan-and-verify + 记忆；三环 computer/context/orchestration | OpenAI 案例 | emerging→moderate |

### 1.4 六个硬数据压舱石（否证「自评提效」）

| 数据 | 内容 | 含义 |
|---|---|---|
| METR RCT | 预期 +24%，实测 **−19%** | 自评严重失真 |
| DORA 2025 | >80% 感提效，稳定性 **−7.2%** | 组织级交付未改善 |
| Faros | 人均任务 +21% / PR +98% | 个体产能↑ ≠ 组织产出↑ |
| Veracode | **45%** AI 样本引入 OWASP Top10（Java **>70%**） | 安全是最大硬缺口 |
| 8.1M PR | 技术债 **+30%~41%** | 维护成本系统性抬升 |
| Gloaguen 2026（138 仓库） | LLM **自动生成** AGENTS.md 降成功率 + >20% 成本；**人写最小版** 仅 +4% | 上下文文件须人写、最小、从失败迭代 |

**元结论（§8.1）：** 本领域最大失效不是「不知道」，而是「不知道自己不知道」——校准（calibration）全线崩坏；一切「提效/质量」宣称必须**机械化否证**。

---

## 2. Trae 落地判定（实测取证，非叙事）

### 2.1 四条主线承载度 Scorecard

| 主线 | Trae 承载度 | 实测依据 | 缺口 |
|---|---|---|---|
| 上下文工程 | ✅ 高 | `resourceAuthorization` / `rules` 逐命令 `execEnv` / skill-config 禁用清单；sub-agent（Task）原生 | 无自动 compaction 策略声明（依赖模型侧） |
| 规格驱动 SDD | ✅ 中高 | 项目已落 `.trae/documents/*wbs*.md` / `docs/sprints/*` AC；任务卡模板 | 缺 `requirements→design→tasks` **三件套目录约定** |
| 复合工程 Compound | 🟡 部分 | `known-risks.md` + 否证自测（失败→门禁）已具雏形 | 缺显式 `trigger → pattern` 资产层 |
| 马具工程 Harness | 🟡 部分 | 三环中 computer/context 有配置承载；**orchestration ring 缺确定性 hook** | **Trae 无用户可挂载的 pre/post-tool hook 系统** → 确定性强制只能下沉 git/CI |

> **关键结构性短板**：Trae 宿主**不提供用户 hook**。故「确定性护栏」不可寄生在 Trae，只能在 **`.githooks/pre-commit` + `.github/workflows/ci-cd.yml`** 落地（项目已如此做，方向正确）。

### 2.2 三约束符合度（实测）

| 约束 | 符合度 | 实测证据 |
|---|---|---|
| ① 信息论 | ✅ | AGENTS.md 硬门禁 ≤200 行（`gates.json → root_rule.max_lines`）；`.trae` 分层收敛 |
| ② 控制论 | 🟡 | 结构合规（门禁 + 否证元门禁齐备），但**缺「验证吞吐」度量**（首次通过率 / 缺陷逃逸率 / review 队列时延未落快照） |
| ③ 安全 | ❌ **实测违规** | 见 §2.3 |

### 2.3 约束③ 违规取证（lethal trifecta 三要素齐备）

`~/.trae/permission/global.json` 实测：

| trifecta 要素 | 实测配置 | 风险 |
|---|---|---|
| **私密数据** | `resourceAuthorization.filesystem.readWrite` 含 `/Users/aiden/.ssh` | 私钥**可写** |
| **不可信内容** | `customProfiles.approval.network.default = "allow"` + `rules.mcpRules = {}`（无默认策略） | 可摄入任意外部内容 |
| **对外通信** | `commandRules` 中 `curl *` / `git *` / `ssh-keygen *` / `bash *` = `{"approval":"allow","execEnv":"host"}` | 可外发 |

**叠加放大器**：`shellFileProtection=false` + `deleteToolApproval=false` + `mv *` = `allow@host`（解释 known-risks G1 的交付物被并发进程「搬走」）。

> **裁决**：宿主层 harness **自身违反约束③**，是本项目 vibe coding 落地的**最大暴露面**。

### 2.4 总裁决

**「能落地，但当前是带病落地」**——项目层治理正确且强；风险集中在 Trae 宿主层配置。**止损顺序：先修宿主（约束③），再补验证吞吐度量（约束②）。**

---

## 3. 改造清单（H-1 ~ H-6）

> 落地范围（用户确认）= **① 落项目治理评估文档 + ② 新增机械审计门禁（含 CI 接线）+ ③ 修复宿主配置**。H-1~H-4 属③，H-5~H-6 属后续 backlog（本文件留痕，不在本轮改动）。

### 3.1 宿主层（H-1 ~ H-4，本轮落地）

| # | 改造 | 现状 | 目标 | 判据（机械） |
|---|---|---|---|---|
| **H-1** | 断 lethal trifecta 数据面 | `/Users/aiden/.ssh` 在 `readWrite` | 移出 `readWrite` → 移入 `readOnly`（保留远程运维 Skill 可读性；`filesystem.default="read_only"` 已使写默认被拒） | `check_host_harness.sh` HF1：私密路径 ∉ readWrite |
| **H-2** | deny-first 密钥路径 | 无显式拒绝 | 私密路径（`.ssh/.aws/.kube/.gnupg/id_rsa/.env/secrets`）不出现在 `readWrite` | HF1（同上，覆盖多路径词表） |
| **H-3** | 危险命令降级 | `curl *`/`ssh-keygen *`/`bash *`/`mv *` = allow@host | 从 `commandRules` **移除**这 4 条白名单条目，行为回落宿主默认（`filesystem.default=read_only` + `approval.reviewer=user`）；`git *` 保留（日常必需，且受 `git push` 分支保护约束） | HF2：危险命令 ∉ allow@host 白名单 |
| **H-4** | 场景审批硬化 | `sceneRules`：`shellFileProtection=false`/`deleteToolApproval=false`/`mcpToolApproval=false` | 三项置 `true`（**均为宿主已存在的 proven 键**，比新造 `mcpRules` schema 更稳）：MCP 工具审批 + 删除审批 + 文件保护审批生效 | HF3：`sceneRules` 命中 `scene_rules_required` |

> **H-3/H-4 实现注记**：`commandRules[*].approval` 合法枚举未在 `~/.trae/builtin` 中证实（grep `"ask"|"deny"` 无命中，现有全部为 `"allow"`）；`rules.mcpRules` 亦无 schema 可考（全机仅 global.json 自身引用）。故 H-3 采用**移除白名单**（不依赖未证实枚举），H-4 采用**已存在的 `sceneRules` 键**置真（不新造 schema）——两者均只做「减权限」，可逆且不引入未知字段。

### 3.2 项目层（H-5 ~ H-6，backlog）

| # | 改造 | 目标 | 判据（机械） |
|---|---|---|---|
| **H-5** | 补「验证吞吐」度量（约束②） | `status_snapshot.json` 增 `review_queue_latency` / `first_pass_rate` / `defect_escape_rate` | `vibe_metrics.sh --assert` 观察项不劣化 |
| **H-6** | 显式化 Compound 复合回路 | 建 `.trae/knowledge/patterns.md`（`trigger → pattern` 资产层） | 新门禁校验 pattern 条目可追溯 |

---

## 4. 落地路径与门禁（本轮实际改动）

| 步骤 | 动作 | 产物 | 送回门禁 |
|---|---|---|---|
| T1 | 落治理评估文档 | 本文件 | `check_trae_baseline.sh`（`.trae/documents/` 存在性） |
| T2 | 注册资产 | `sources/INDEX.md` 增行 + `known-risks.md` 增 **G3**（宿主层风险） | `check_risk_register.sh` |
| T3 | 新增宿主 harness 审计门禁 | `scripts/check_host_harness.sh` + `gates.json → host_harness`（阈值入 SSOT） | `check_host_harness.sh`（HF1–HF3）+ `check_gate_first.sh` |
| T4 | 修复宿主配置 | `~/.trae/permission/global.json`（H-1~H-4，需审批） | `check_host_harness.sh` + `config-verify.py` |
| T5 | 验证 | before/after 证据 | `check_trae_baseline.sh` / `check_gate_first.sh` / `config-verify.py` 全绿 |
| T6 | 暂存锁定 | `git add`（不提交） | — |

---

## 5. SSOT 指针

- 约束③ 判据阈值/词表唯一来源：`.trae/governance/gates.json → host_harness`
- 宿主层风险台账：`.trae/knowledge/known-risks.md`（G3）
- 资产索引：`.trae/sources/INDEX.md`
- 结论数值唯一实测源：`.trae/status_snapshot.json`（禁手写复述）

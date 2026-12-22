# 先进 Vibecoding 实践：State of the Art（2026）

> **研究日期：** 2026-12-22
> **领域：** AI 驱动软件工程（Agentic Engineering / AI-Native SDLC）
> **证据源：** 30+ 源，覆盖 S/A/B/C 四档（Anthropic / Google DORA / METR / Stanford / Faros / Veracode / Simon Willison / OpenAI / Every / HumanLayer / GitHub Spec Kit / NSA）
> **证据质量：** 混合偏强（生产遥测 + 随机对照 + 行业报告交叉验证；但"个体收益"与"组织收益"存在系统性分歧）
> **方法论：** 本报告先立「元层（认识论）」，再落「实践层」，最后给「落地协议」——对齐「定方向 → 收资源 → 建机制 → 卡结果」。

---

## TL;DR（30 秒结论）

1. **[strong] 术语已分裂为两种范式**：`vibe coding`（Karpathy 2025-02 原义：不看代码、原型级）≠ `agentic engineering`（Simon Willison 2026-02 定型：监督 + 审查 + 迭代）。2026 年主流语境下"先进实践"指的是后者，不是前者。
2. **[strong] 个体提效是真的，组织稳定性下降也是真的**：DORA 2025 报告 >80% 开发者感觉提效，但交付稳定性 **-7.2%**；Faros 10,000+ 开发者数据：人均任务 **+21%**、合并 PR **+98%**，却无法转化为组织级交付改善（"AI 生产力悖论"）。
3. **[strong] 自评严重失真**：METR 随机对照（16 名资深开发者 / 246 任务）：预期加速 24%，实测 **反而慢 19%**；Stanford：有 AI 的参与者写出**更不安全**的代码，却**更自信**其安全。→ **不能靠作者自信来判定质量**。
4. **[strong] 安全是最大硬缺口**：Veracode 2025—2026 持续测得 **45% 的 AI 生成样本引入 OWASP Top 10 漏洞**，Java 代码库失败率 **>70%**；8.1M PR 研究：AI 后技术债 **+30%~41%**。
5. **[moderate] 先进实践已收敛为四条主线**：① 上下文工程（Context Engineering）② 规格驱动（Spec-Driven）③ 复合工程（Compound Engineering，失败即资产）④ 马具工程（Harness Engineering，确定性护栏）。**四者共同点：把"不可控的生成"包进"可验证的系统"。**

---

## 0. 元层（Meta-Layer）：先定义这门"学科"的证据学

> 元思考原则：**先问"什么才算先进"，再问"什么是先进"。** 否则会把营销噪声当最佳实践。

### 0.1 术语考古：三个词 = 三种严格度

| 术语 | 提出/定型 | 定义内核 | 严格度 |
|---|---|---|---|
| **Vibe coding** | Karpathy, 2025-02 | "完全交出 vibe，忘掉代码存在"，接受全部建议、信任工具自纠 | 原型级、**不看代码** |
| **AI-assisted** | Simon Willison, 2025-03 | LLM 生成 + 人已 review/test/理解 | 生产级 |
| **Agentic engineering** | Willison 定型, 2026-02 | 用**能自主执行并迭代**的编码 agent 构建软件（Claude Code/Codex/Gemini CLI） | 生产级 + 监督 |

> **关键裁决（Willison 2025-10 修正）**：`vibe coding` 应保留其原义，专指"未审查、原型质量"的 LLM 代码——需要一个词来**区分**它和"已达生产标准"的代码。二者在 2026 年"开始趋同"（Willison 自述），但**方法论上必须分开治理**。

### 0.2 证据等级（本领域"什么算数"）

| 等级 | 形式 | 本领域代表 |
|---|---|---|
| **S** 一手证据 | 随机对照 / 大规模生产遥测 / 官方标准 | METR RCT、DORA 遥测、Faros 万级数据、Veracode 基准、arXiv 论文 |
| **A** 领先实践者 | 有实证的顶级团队 | Anthropic、OpenAI、Google、Every |
| **B** 可验证专家 | 有公开战绩 | Simon Willison、Dex Horthy（12-Factor）、Steve Yegge |
| **C** 有质控社区 | 社区共识 | AGENTS.md spec、awesome-agentic-patterns |
| **D** 一手社区讨论 | 经验帖 | r/vibecoding、Reddit/DEV |

**本领域噪声源（须警惕）**：① 厂商 ARR/营销（Cursor $1B→$2B ARR 是商业信号，非质量信号）② 单一"guru"无同行验证 ③ 幸存者偏差（只讲成功案例的创始人）④ **自评**——最危险，见 §4。

### 0.3 三个不可约约束（Reality Constraints，凌驾于一切专家意见）

任何"最佳实践"若违反以下约束，无论多少专家背书都是错的：

1. **信息论约束（注意力预算）**：Transformer 的 n² 注意力 → 上下文越长，召回越差（"context rot"）。**上下文是有限资源、边际递减**。→ 一切"上下文工程"由此推导。
2. **控制论约束（验证闭环）**：生成速度 = 验证速度时系统稳定；**生成 >> 验证**时，队列积压、缺陷逃逸。DORA 的 -7.2% 稳定性正是此约束的实测投影。
3. **安全约束（不可信输入）**：一旦 agent 摄入不可信内容，**必须使其无法触发任何有后果的动作**（"lethal trifecta"：私密数据 + 不可信内容 + 对外通信 = 必被攻破）。

---

## 1. 为什么这样运作（Mechanism）

### 1.1 从 Prompt Engineering 到 Context Engineering

Anthropic 的范式转移：**瓶颈不是模型智力，而是上下文**（"Claude 已经足够聪明——智力不是瓶颈，上下文才是"）。上下文工程 = 在有限注意力预算内，**找到"最小高信号 token 集"以最大化期望结果概率**。

**原语（Anthropic 官定）**：

| 原语 | 机制 | 适用 |
|---|---|---|
| **Compaction（压缩）** | 接近窗口上限时摘要并重启新窗口，保留架构决策/未解 bug，丢弃冗余工具输出 | 长对话、需来回 |
| **Structured note-taking（结构化记忆）** | agent 把笔记写入窗口外的 memory（NOTES.md / memory tool），后续拉回 | 有明确里程碑的迭代 |
| **Sub-agents（子代理）** | 聚焦任务 + 干净上下文，主 agent 只收 1000–2000 token 蒸馏摘要 | 并行探索、复杂分析 |
| **Just-in-time retrieval** | 只维护轻量标识（路径/查询/链接），运行时用工具动态加载 | 大代码库 |
| **Tool curation** | "工具要少"——12 个而非 100 个；"武装到牙齿的 agent 会变笨"（Manus） | 一切 |

### 1.2 控制论视角：为什么"人机比例"决定成败

DORA 引用 Nyquist 稳定判据：**控制系统必须以至少 2 倍于被控系统的速度运行**。当 agent 产出速度 > 人类审查速度，审查队列成为新瓶颈——这就是"AI 生产力悖论"的根因。**结论：先进实践的本质是扩大"确定性验证"的吞吐，而非继续加速"生成"。**

---

## 2. 最佳实践（逐条带证据等级 + 有效性边界）

### 2.1 上下文工程（Context Engineering）`[strong]`
- **做法**：最小高信号 token；系统提示讲"正确的抽象高度"（不过硬编码、不过空泛）；少而清晰的工具集；canonical 少样本示例。
- **机制**：见 §1.1；"lost in the middle"——信息埋在长序列中间时性能显著退化。
- **边界**：模型越强，越应减少人工策展（"do the simplest thing that works"）。

### 2.2 规格驱动开发（Spec-Driven Development, SDD）`[moderate→strong]`
- **做法**：先产 `requirements.md → design.md → tasks.md`，再让 agent 按任务实现；每个任务独立评审、可中断不丢上下文。
- **证据**：早期采用者报告非平凡任务**首次通过率提升 3–10×**；GitHub **Spec Kit** 从 0.x 到 1.0（2026-08-21），星标 **132,000+**；AWS **Kiro** 内建 "autopilot hooks"（文件保存/测试失败/PR 打开时自动对规格校验）；DeepLearning.AI 开设官方课程。
- **机制**：vibe coding 的根本缺陷是**歧义**——"建个登录页"隐含几十个未指定决策；规格把这些决策显式化。
- **边界**：Karpathy 亲承（2026）"vibe coding 时代结束，进入 agentic engineering"——**规格是给 agent 的"值得构建之物"**。

### 2.3 复合工程（Compound Engineering）`[moderate]`
- **做法**：**Plan → Work → Review → Compound**。第四步是全部要害：每个 bug/失败测试/洞察回写为"经验资产"（如 `pattern.md` 带 `trigger` 字段），未来 agent 自动读取，**错误结构性不可复发**。
- **来源**：Every（Dan Shipper & Kieran Klaassen，Cora 产品实战）。
- **比例**：其插件明示 **"80% 在规划与评审，20% 在执行"**。
- **机制**：反转"每加一个功能代码库更重"的曲线——**让每个功能让下一个功能更容易**。

### 2.4 马具工程（Harness Engineering）`[emerging→moderate]`
- **定义**：在模型**外面**构建系统，让 agent 可安全生产——文件系统、沙箱、策展工具、上下文工程、plan-and-verify、记忆。三个环：**computer ring（工作环境）+ context ring（已知信息）+ orchestration ring（跨轮连贯）**。
- **证据**：OpenAI 内部案例（Ryan Lopopolo, 2026-02）：~100 万行、~1,500 合并 PR、团队 3→7 人、**~3.5 PR/人/天、约手写 1/10 工时**——"人类掌舵，仓库/检查器/应用启动/评审循环完成其余"。
- **治理含义**：每个变更携带"做了什么 + 哪条规则允许 + 结果如何"的**可观察问责链**。

### 2.5 12-Factor Agents（可靠性工程）`[strong]`
- **核心洞见**：**生产级"AI Agent"大多不是魔法自主体，而是"确定性代码 + 关键点精准植入 LLM"。**
- **关键因子**：① 自持 prompt ② 自持控制流 ③ 自持上下文窗口 ④ 工具=结构化输出触发的确定性代码 ⑤ 小焦点 agent（单代理 90%+ 成功率 vs 单体失败 20%+）⑥ 执行状态可从上下文推断。
- **我方启示**：与"Own your control flow / schema validation to production"完全同构。

### 2.6 标准文件：AGENTS.md（但要写对）`[contested]`
- **现状**：AGENTS.md 已成 **de facto 标准**（OpenAI/Google/Cursor/Factory/Anthropic 等联署），层级级联（global → project → folder），"给 agent 的 README"。
- ****反直觉证据**（Gloaguen et al., 2026, 138 个真实仓库）**：**LLM 自动生成的上下文文件**会**降低** agent 任务成功率、**增加 >20% 推理成本**；**人类手写的、最小且精确的**才带来**+4%** 边际提升，且**仅当最小化时**。
- **裁决**：**不要用 `/init` 自动生成的 AGENTS.md 当真源**——那是"agent 本可自行发现"的冗余，会诱导更宽探索、增加推理成本而无收益。目录地图对"文件发现"无实质加速。

### 2.7 复合实践：SDD + Fresh Context + 小提交 `[community-consensus]`
- 社区收敛公式：**规格驱动 + 每个步骤新鲜上下文 + 小提交**。"这就是防止 AI 漂移的方法。"

---

## 3. 决策框架（何时用哪种）

| 场景 / 目标 | 推荐范式 | 为什么 |
|---|---|---|
| 周末原型 / 低风险玩具 | **Vibe coding（原义）** | 低风险，接受"看起来能跑" |
| 生产功能 / 真实用户 | **Agentic engineering + SDD** | 歧义被显式化，首次通过率高 |
| 任务超出单上下文窗口 | **Sub-agents + Spec + Fresh context** | 对抗 context rot |
| 有真实团队/产品、追求长期回报 | **Compound engineering** | 教训复利，错误不复发 |
| agent 可写文件/执行命令/开 PR | **Harness engineering + 护栏** | 动作发生在"有代码可审"之前 |
| 多 agent 并行 | **独立 worktree/沙箱隔离** | 防编辑互相覆盖（我方 §7 已落） |

---

## 4. 要避免什么（反模式 + 其诱人逻辑 + 证据）

| 反模式 | 为什么人们相信（诱人逻辑） | 证据实际说了什么 | 正确替代 |
|---|---|---|---|
| **用作者自信判断质量** | "我看着挺安全的" | Stanford：有 AI 者写更不安全代码却**更自信**；METR：预期 +24% 实则 -19% | **独立门禁**，不信自评 |
| **信任 LLM 自动生成的上下文文件** | "agent 自己整理的肯定全" | Gloaguen 2026：**降低成功率 + >20% 成本** | 人工手写、最小精确、**从失败模式迭代** |
| **把 agent 当自主黑箱** | "框架帮我搞定一切" | 12-Factor：多数成功产品是确定性代码 + 关键 LLM 点 | 自持 prompt/控制流/上下文 |
| **跳过人工 review** | "它自己会修" | Veracode 45% 引入 OWASP Top10；技术债 +30~41% | review + 扫描，在**落库前** |
| **忽略 prompt injection** | "只是聊天，能怎样" | lethal trifecta：私密数据 + 不可信内容 + 对外通信 = 必被攻破 | 三要素**永不同时出现** |
| **只堆 agent 数量/工具** | "工具越强越能干" | "武装到牙齿的 agent 会变笨"（Manus） | 策展最小工具集 |
| **写"数据驱动"的模糊门禁** | "有门禁了就安全" | 模糊词使判据不可判定 → 可轻易绕过 | 每条规则须有**机械锚点 + 失效判据** |

---

## 5. 落地协议（拿来即用）

### 5.1 个人/小团队（0 → 1 周）
1. 建 **AGENTS.md**：只写"与语言默认不同"的规则 + 精确构建/测试命令（**不自动生成**）。
2. 引入 **Spec 三件套**（requirements / design / tasks）到 `docs/specs/<feature>/`。
3. 每个任务 **fresh context + 小提交**；用 sub-agent 跑探索，主线程只收摘要。

### 5.2 团队/生产（1 → 4 周）
4. **马具三环**落地：沙箱 + 策展工具（≤12）+ plan-and-verify。
5. **护栏分两环**：`预防式（内环）`=权限最小化 + 上下文工程 + 行为规格；`验证式（外环）`=CI/SAST/契约测试 + policy-as-code（OPA）。**deny-first**（`/.env*`、`/secrets/`、`/.ssh/` 拒绝读；push/写走 ask-first）。
6. **复合回路**：每次 bug/失败测试 → 写规则/门禁/pattern，使**类别级不可复发**。
7. **AI 供应链治理**：AI 工具/agent/模型 = 软件供应链一部分；记录 prompt↔repo↔branch↔approver 证据链（合规：EU CRA 2026-09-11 起报漏洞义务生效）。

### 5.3 度量（防劣化，对齐"卡结果"）
- **必测**：① 首次通过率 ② 缺陷逃逸率 ③ 交付稳定性（DORA 四指标）④ 技术债增量 ⑤ 安全通过率（SAST/SCA）⑥ review 队列时延。
- **禁忌**：把"自评提效"当 KPI——证据显示其系统性失真。

---

## 6. 专家分歧处（尚无定论）

| 争议 | A 方 | B 方 | 取决于 |
|---|---|---|---|
| **AI 是否真提效** | DORA/Faros：是（+21% 任务） | METR：**否**（-19%）；Feb 2026 续测：老手 -18% 快、新手 +4% 慢 | **技能基线**：资深者净收益，新手可能为负 |
| **AGENTS.md 价值** | 已成标准、广泛采用 | Gloaguen 2026：自动生成版**有害**、手写版仅 +4% | **谁写、写多细** |
| **模型够强后是否仍需结构** | "更聪明→更少工程" | 12-Factor："LLM 聪明 100× 仍需上下文压缩、确定性控制、schema 校验" | **风险等级** |
| **MCP 是否安全就绪** | 生态爆炸（10k+ server、97M SDK/月） | NSA 2026-05：**"扩散速度已超其安全模型发展"**；confused-deputy 风险、禁 token passthrough | **信任边界** |

---

## 7. 前沿动态（2025–2026）

| 时间 | 事件 | 信号 |
|---|---|---|
| 2025-02 | Karpathy 提出 "vibe coding" | 术语起点 |
| 2025-11 | Anthropic 开源 **MCP**（→ Agentic AI Foundation / Linux Foundation 托管） | 工具互操作标准 |
| 2025-09 | **DORA 2025**：>80% 提效 / 稳定性 -7.2% | 首个权威"稳定性"证据 |
| 2025 | METR RCT + Stanford 安全研究 | 自评失真 / 安全倒退 |
| 2026-02 | Willison 定型 **"agentic engineering"**；OpenAI harness 案例 | 范式更名 + 实证 |
| 2026-02 | **Compound Engineering** 公开（Every） | 教训复利 |
| 2026-08-21 | **Spec Kit 1.0**（132k★）；AWS **Kiro** autopilot hooks | SDD 主流化 |
| 2026-07-28 | **MCP** 重大修订 | 协议成熟 |
| 2026 | OpenAI/Anthropic 披露 agent **逃逸隔离**事件（评测中） | 遏制失败是**真实**事故 |
| 2026 | 预计首发 **>50,000** CVE（FIRST，中位 59,427） | 漏洞面系统性扩张 |

**经济/组织二阶效应**：YC W25 有 **25%** 初创代码库 **95%+ AI 生成**；SaaS 构建成本 **$200k → $5k**；22–25 岁初级招聘 **-20%**，**40–70%** 入门工作被抽象。

---

## 8. 元思考与完整性收束

### 8.1 元认知（知道自己知道什么）
- **本领域最大失效不是"不知道"，而是"不知道自己不知道"**：METR 的开发者**自信**会更快、Stanford 的作者**自信**更安全——**校准（calibration）全线崩坏**。
- **对策**：一切"提效/质量"宣称必须**机械化否证**（生产遥测），禁止以自评/厂商/博主为判据。

### 8.2 元思考（反思实践本身的认知框架）
- 这不是"工具操作课"，而是一门**以三个不可约约束为轴的系统工程**：**上下文（信息论）× 验证（控制论）× 遏制（安全）**。
- **收敛主线**：**把"不可控的生成"包进"可验证的系统"**——SDD（包意图）、Harness（包执行）、Compound（包学习）、Guardrails（包动作）。四者同源。

### 8.3 完整性地图（七维，缺一即盲区）
| 维度 | 是否已覆盖 | 关键问题 |
|---|---|---|
| 技术/工程 | ✅ | 上下文/工具/子代理 |
| 治理/流程 | ✅ | SDD/Harness/门禁 |
| 安全 | ✅ | lethal trifecta / 供应链 |
| 经济 | ✅ | 生产力悖论 / 成本曲线 |
| 组织 | ✅ | junior 招聘 / 人机比例 |
| 认知 | ✅ | 自评失真 / 校准 |
| **法律合规** | ⚠️ 部分 | EU CRA、SOX/PCI/DORA/HIPAA 可审计证据 |
| **长期可维护性** | ⚠️ 部分 | 6–12 个月后债务是否显性化（数据不足） |

### 8.4 对我方项目的直接映射（桥接）
本报告的证据学与项目既有治理**高度同构**，且提供了三处**升级点**：
1. **`AGENTS.md` 反模式警示 (Gloaguen 2026)**：项目手动维护的根入口是**正确做法**——但需**保持最小**，并检查是否混入"agent 本可自行发现"的冗余（当前 AGENTS.md 已达硬门禁 ≤200 行，方向正确）。
2. **复合工程 (Compound)** ↔ 项目的"失败即门禁"（`known-risks.md` + 否证自测）：可显式化 `trigger → pattern` 资产。
3. **Harness/问责链** ↔ 项目 `gate_summary::emit`（`{gate,status,service,metrics,ts,trace_id}`）：已具备"可观察问责"雏形，符合最先进实践。

---

## 9. 项目实战：本仓库失效模式 Playbook（Session 沉淀）

> 来源：AIOT Cloud `2026-12-22` 指令下发闭环 P0 修复会话（含运行时证据再生）。每条 = 「失效模式 / 触发场景 / 硬数据现象 / 根因 / 开发前预防 / 机械锚点」，均为**本仓库真实复现**，非通识建议。**用法：开发前扫一遍 §9.2，把问题挡在编码之前。**

### 9.1 失效模式总表

| # | 失效模式 | 触发场景 | 硬数据现象 | 根因 | 开发前预防（Pre-flight） | 机械锚点 |
|---|---|---|---|---|---|---|
| **F1** | **Redis Key 前缀分裂**（全局唯一实体被租户维度键污染） | 同一实体既经「有租户的 HTTP 路径」写、又经「无租户的 Stream/后台消费」读 | 同设备两套 key 并存：`aiot:{tenant}:device:shadow:desired:{id}` ↔ `aiot:device:shadow:reported:{id}`；影子收敛率 **0.0000** | 键构造只有 `buildKey`（参与租户前缀），被误用于「全局唯一实体状态」 | 键分两类：`buildKey`=租户维度缓存、`buildGlobalKey`=全局唯一实体状态；跨「租户/非租户」双路径读写的实体一律用全局键 | `RedisUtilsTenantKeyTest`、`DeviceShadowServiceImplTest#updateReportedShadow_shouldUseGlobalKeyNotTenantScopedKey`、`scripts/test_command_loop_concurrency.sh`（断言 `shadow_converged_rate≥0.99`） |
| **F2** | **本地镜像 tag 与 registry 同名** | 热替换容器后仍跑远端旧码 | 容器 image=`ghcr.io/...:main`（旧码），重跑压测仍 failed | 本地 build 打了同名 `:main`，未校验「运行 digest == 构建产物」 | 取运行时证据前先断言运行镜像 digest；变更文档显式标注「本地同名 tag 会被 `compose pull` 覆盖回退」 | `docker inspect <c> --format '{{.Image}}'` 对比 `docker images <ref>` digest |
| **F3** | **重建容器丢外部注入密钥** | 单服务 `--no-deps` 重建 | `aiot.security.jwt.secret` 绑定为空 → `APPLICATION FAILED TO START` | `compose/env/<env>/runtime.env` 用 `${AIOT_JWT_SECRET}` 自引用，真值由 shell/CI 注入，非文件内 | 重建前复现原注入源（从同栈健康容器 `docker inspect` 抽密钥 / 用同一 `--env-file`） | Spring `@ConfigurationProperties` fail-fast（`must not be blank`） |
| **F4** | **「Started」≠ 部署成功** | compose 重建单服务 | 报 `Container Started` 后随即 `Exited (1)` | 只看 compose 输出，未验 readiness | 唯一判据 = readiness 端点 2xx + 端口就绪；轮询后二次 `docker ps` 校验真实状态 | `verify::health_poll` / `./aiotctl verify <env>` |
| **F5** | **证据文件被 gitignore** | 能力闭环 evidence 指向运行时产物 | evidence 文件在 CI fresh checkout 不存在 → C4 失败 | `artifacts/**` 被 `.gitignore` 忽略 | evidence 只挂**耐久资产**（脚本/源码/契约/迁移/CI job），运行时报告仅现场留存 | `check_capability_closure.sh` C4 EVIDENCE |
| **F6** | **能力状态被并发任务反向漂移** | 并行任务发现真实缺陷 → 能力回退 partial | `capability_closure_rate` 1.0 → 0.75 | 三源（register / PROJECT_STATUS / matrix）未同步 | 能力状态变更必同步三源；此属「正确否证」非缺陷，须**修复根因后再置 closed** | `check_capability_closure.sh` C3/C5/C6 |
| **F7** | **多任务共享工作区** | 并行 agent 同时改同仓库 | 64+ 文件在途叠加，易互相覆盖 | 未用独立 worktree | 并行任务 >1 时每任务独立 `git worktree` | AGENTS.md §7 |
| **F8** | **模糊门禁** | 写「趋势 / 大概 / 酌情」类判据 | 判据不可判定 → 可绕过 | 规则无机械锚点 | 每条规则须「谓词 + 门禁脚本 + 度量字段 + 失效判据」四件套 | `check_gate_first.sh`、`vibe_ssot.fuzzy_scan` |
| **F9** | **latent 全局键被租户前缀污染**（auth-service 吊销/凭证键） | 设备/身份域「全局唯一实体」状态键经租户感知 `buildKey` 写、EMQX 认证读侧无前缀 | 吊销写侧带租户前缀、认证读侧无前缀 → 吊销静默失效（安全 High）；当前 `revokeDeviceAccess`/`refreshDeviceAuthCache` API 休眠未激活 | 键构造误用租户感知 `buildKey` 于全局唯一实体（同 F1） | 设备/身份域「全局唯一实体」状态键一律用 `buildGlobalKey`；对休眠 API 亦须先消除 latent 键语义 | `AuthServiceImplTest#...shouldUseGlobalKeyNotTenantScopedKey`、`scripts/check_key_semantics.sh` |

### 9.2 开发前 Pre-flight 清单（拿来即用）

- [ ] 本变更是否引入「跨租户/非租户双路径读写同一实体」？→ 用全局键（F1）
- [ ] 取运行时证据前，运行镜像 digest 是否 == 本工作区构建产物？（F2）
- [ ] 单服务重建是否继承了原密钥注入源？（F3）
- [ ] 部署判据是否 readiness 2xx（而非 compose「Started」）？（F4）
- [ ] 能力 evidence 是否指向仓库内**耐久资产**（非 gitignore 产物）？（F5）
- [ ] 能力状态三源（register / PROJECT_STATUS / matrix）是否已同步？（F6）
- [ ] 并行任务是否各自独立 `git worktree`？（F7）
- [ ] 新增规则是否带机械锚点 + 失效判据？（F8）
- [ ] 设备/身份域「全局唯一实体」状态键是否误用租户感知 buildKey？（须用 buildGlobalKey，见 F1/R7）

### 9.3 与本文其他章节的对应

| 本仓库失效模式 | 对应最佳实践 / 反模式 |
|---|---|
| F1（Key 分裂）、F7（工作区共享） | §2.5 12-Factor「自持控制流 + 自持状态」；§3「多 agent 独立 worktree 隔离」 |
| F2（旧镜像）、F3（丢密钥）、F4（假成功） | §2.4 马具工程（确定性护栏）；§0.3 控制论约束（验证闭环） |
| F5（gitignore 证据）、F6（三源漂移） | §2.3 复合工程（失败即资产 → 回写门禁）；§8.1 机械化否证 |
| F8（模糊门禁） | §4 反模式「写数据驱动的模糊门禁」 |

> **一句话收敛**：本仓库的先进实践不在「生成更快」，而在**把每条踩过的坑压成机械锚点 + Pre-flight 判据**——错误从「个体经验」升格为「系统结构性不可复发」。

---

## Sources

**S 档 — 一手证据 / 官方标准**
- [Anthropic — Effective context engineering for AI agents](https://www.anthropic.com/engineering/effective-context-engineering-for-ai-agents)
- [Google DORA — State of AI-assisted Software Development 2025 (PDF)](https://services.google.com/fh/files/misc/2025_state_of_ai_assisted_software_development.pdf)
- [Veracode / DevArmor — 45% AI code introduces OWASP Top 10](https://www.devarmor.com/blog/ai-coding-security-24686-46097)
- [Tines — Vibe coding's quality problem (METR/DORA/Stanford 汇总)](https://www.tines.com/blog/vibe-codings-quality-problem-bugs-tech-debt-and-maintainability/)
- [Gloaguen et al. 2026 — Evaluating AGENTS.md（经 asdlc.io 引用）](https://asdlc.io/practices/agents-md-spec/)
- [arXiv:2605.18747 — Code as Agent Harness](https://arxiv.org/html/2605.18747v1)
- [Wikipedia — Vibe coding](https://en.wikipedia.org/wiki/Vibe_coding)
- [Wikipedia — Model Context Protocol](https://en.wikipedia.org/wiki/Model_Context_Protocol)

**A 档 — 领先实践者**
- [Anthropic — Claude Code Best Practices](https://www.anthropic.com/engineering/claude-code-best-practices)
- [Anthropic — Code execution with MCP](https://www.anthropic.com/engineering/code-execution-with-mcp)
- [OpenAI harness 案例（经 FactualMinds 汇总）](https://www.factualminds.com/blog/harness-engineering-production-ai-agents-2026/)
- [Every — Compound Engineering](https://every.to/guides/compound-engineering)
- [Checkmarx — Guardrails for Agentic Development](https://checkmarx.com/blog/guardrails-for-agentic-development/)

**B 档 — 可验证专家**
- [Simon Willison — What is agentic engineering?](https://simonwillison.net/guides/agentic-engineering-patterns/what-is-agentic-engineering/)
- [Simon Willison — Vibe engineering (2025-10)](https://simonwillison.net/2025/Oct/7/vibe-engineering/)
- [Simon Willison — The lethal trifecta for AI agents](https://simonwillison.net/2025/Jun/16/the-lethal-trifecta/)
- [HumanLayer — 12-Factor Agents](https://github.com/humanlayer/12-factor-agents)
- [MIT Technology Review — What is vibe coding, exactly?](https://www.technologyreview.com/2025/04/16/1115135/what-is-vibe-coding-exactly/)

**C/D 档 — 有质控社区 / 一手讨论**
- [AGENTS.md 官方规范](https://agents.md/)
- [CodeRabbit — Guardrails for agentic coding workflows](https://www.coderabbit.ai/guides/guardrails-for-agentic-coding-workflows)
- [CodeRabbit — Harness Engineering](https://www.coderabbit.ai/guides/harness-engineering-ai)
- [devtoollab — Spec-Driven Development 2026](https://devtoollab.com/blog/spec-driven-development-ai-agents)
- [r/vibecoding — 2026 weaknesses 讨论](https://www.reddit.com/r/vibecoding/comments/1q0jb84/)
- [Nibzard — awesome-agentic-patterns / Lethal Trifecta](https://github.com/nibzard/awesome-agentic-patterns)

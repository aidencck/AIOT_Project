# 元审计清单（META AUDIT）

> 定位：治理体系的**自我审计**纪律。治「用元认知（审计自己的审计过程）+ 元逻辑（审计命题是否成立）复盘治理产物」的根因。
> 一句话：**任何度量北极星，必须能被否证——否则它是在度量『度量本身』，而非事实。**
> 硬门禁判据（唯一口径）：声明 `runnable=true` 的治理维度，其否证动作必须实跑且令对应门禁返回 `expect_rc`（`scripts/check_gate_selftest.sh`）。

## 1. 触发时机

- 每次新增/修改一条 `governance_dimensions` 维度（含改 `mechanized` / `anchor` / `negative_test`）。
- 每次修订北极星口径（`governance_landing_ratio` / `governance_depth_ratio` 定义或分母）。
- 每轮 L4 复盘（`vibe_ops_master` 沉淀阶段）结束时。

## 2. 元审计三纪律

| # | 纪律 | 反模式（禁止） | 机械判据 |
|---|---|---|---|
| D1 | **否证优先**：先问「什么输入会让这条门禁变红」 | 只验正向（门禁绿灯）不验反向（门禁能否失败） | 维度须带 `negative_test{cmd,expect_rc}`；`runnable=true` 者由元门禁实跑（RC==expect_rc） |
| D2 | **名实一致**：门禁名称必须等于其实际断言对象 | 把「与派生快照自洽」命名为「与实际一致」 | `risk_register.semantics` 显式标注「NOT code-truth」；`drift` 段声明数据来源 |
| D3 | **锚点诚实**：区分「可由代码重生成的事实（code）」与「仅由人声明文本承载（human）」 | 把二者等权计入同一比率，制造「虚假深度」 | 每维须带 `anchor ∈ {code,human}`；`governance_depth_ratio` 按权重（code=1.0 / human=0.5）加权 |

## 3. 元逻辑命题审计（P1–P4）与结构盲区

对「机械化治理」这一命题的元逻辑拆解——每条命题都曾被认为成立，审计后证伪或限缩：

| 命题 | 原陈述 | 审计结论 | 修正 |
|---|---|---|---|
| P1 | ratio 分母（declared 维数）稳定 | **证伪**：分母可被人为增删（Goodhart 稀释） | F4：快照落 `declared_ids` + `adr_count`；declared↑ 须 adr_count↑（`vibe_metrics.sh --assert`） |
| P2 | 各维度「含金量」等权 | **证伪**：端口锚代码、职责锚人文本，含金量差数量级 | F3：引入 `anchor` 权重 + `governance_depth_ratio` |
| P3 | 「机械化」= 「建门禁脚本」 | **限缩**：须区分**结构谓词**（可静态判定）与**行为谓词**（须实跑） | F1：`negative_test` 有效性哨兵——无有效否证动作不计入分子 |
| P4 | 门禁「与实际一致」 | **证伪**：快照派生于同一文档，与代码事实零连接 | F4：`risk_register.semantics` 命名诚实化（snapshot_self_consistency） |

三类结构盲区（递归自指 / 锚点错位 / 真理层悬空）：

| 盲区 | 危害 | 对策 |
|---|---|---|
| 递归自指 | ratio 可被「空壳门禁」（`exit 0` 脚本）刷分 | F1 否证哨兵 + 元门禁（D1） |
| 锚点错位 | 「多副本比对」<「SSOT 下沉」<「从代码生成」，价值递减却同分 | F3 `anchor` 权重 |
| 真理层悬空 | 无门禁确保 SSOT ≡ 代码事实 | F5 生成器优先：把「多副本比对」升为「从 SSOT 重写生成」（§6，W8 已收敛 3 维） |

## 4. 修正项落地载体（F1–F5）

| 修正 | 内容 | 承载文件 |
|---|---|---|
| F1 | 有效性哨兵：分子 = `{mechanized 且 negative_test 有效}` | `gates.json`(negative_test) + `gen_status_snapshot.sh`(valid_mechanized) + `check_gate_selftest.sh` |
| F2 | 语义双层：文本一致 + 已知偏差须显式登记 `[gap:<id>]` | `check_code_doc_drift.sh`(D4) + `gates.json.drift.responsibility_known_gaps` |
| F3 | 生成器优先 + `anchor` 权重 → `governance_depth_ratio` | `gates.json`(anchor) + `gen_status_snapshot.sh`(depth_ratio) |
| F4 | 命名诚实 + 分母防稀释（`declared_ids`/`adr_count`） | `gen_status_snapshot.sh` + `vibe_metrics.sh --assert` |
| F5 | 真理层收敛：托管事实从 SSOT 重写生成，`human` 锚点升 `code` | `gen_topology.py`(AIOT-GEN `service-table`/`readme-status`) + `architecture-map.md` + `README.md` + `gates.json`(anchor) |

## 5. 判定谓词与门禁脚本

| 项 | 内容 |
|---|---|
| 谓词 | 声明 `runnable=true` 的维度否证通过率 = 100% 且 SSOT⊆实现 |
| 门禁脚本 | `scripts/check_gate_selftest.sh`（job `doc-code-drift-guard`） |
| 度量字段 | `valid_mechanized`（有效机械化维度数，落 `status_snapshot.json`） |
| 阈值 | =100%（硬门禁）；SSOT 声明 runnable 却无注入口实现 = 漂移失败 |
| 频率 | 每次 PR（CI 阻断） |
| 责任 | 平台 / 架构 |

## 6. 元审计待办（真理层悬空收敛）

- ✅ **已收敛（W8）**：`service_table` / `maturity_status` / `service_responsibility` 三维由「多副本比对（human）」升为「生成器派生（code）」——`architecture-map §1`（`<!-- AIOT-GEN: service-table -->`）与 `README『项目状态』`（`<!-- AIOT-GEN: readme-status -->`）现由 `scripts/gen_topology.py` 从 `services.json`（+ `gates.json` 成熟度词表 / 已登记偏差）**重写**，禁手改。`gen_topology.py --check`（D1）+ D2/D3/D4 双重阻断手改；实测 `governance_depth_ratio` 见 `.trae/status_snapshot.json`（唯一来源）。
- 余下 `anchor=human` 维度评估：`rule_mirror` 可进一步升级为「锚点 token 从 `.cursorrules` 机检抽取」；`struct_debt` / `risk_register` 的真值在代码/issue 侧（非本仓库文本），短期保持 `human` 并如实标注，不做伪 code 化。
- 例：`service_responsibility` 的 `[gap:auth-account-ownership]` 待 W1 边界裁决（ADR）后消解；标注现由生成器从 `gates.json.drift.responsibility_known_gaps` 渲染，消解即从登记表移除（生成区随之更新）。
- 新增维度一律先落 `negative_test`，`runnable` 缺省 `false`（诚实：不能实跑就不声明可实跑）。

## 7. 自检命令

```bash
bash scripts/check_gate_selftest.sh            # 实跑全部 runnable 维度的否证动作
bash scripts/check_gate_selftest.sh port       # 单维度（须为 SSOT 声明 runnable）
bash scripts/gen_status_snapshot.sh            # 刷新 landing_ratio / depth_ratio（唯一来源）
bash scripts/vibe_metrics.sh --assert          # 断言交付健康不劣化（治理自指指标入观察集，仅报告）
```

## 8. 冻结纪律（W9 全量收敛）

> 治 R1/R4「治理层只增不减、规模压过产品层」。**默认冻结新增治理资产**：新增 `scripts/check_*.sh` / 治理维度 / `.trae` 治理文件，须同轮登记**退役对价**（退役等量或更多既有资产）。本节锚点 = `human`（Z1/Z3 暂由 PR 评审 + 调用点扫描人工执行，**未机械化前不声称为硬门禁**；Z2/Z4 已机械化）。

| 纪律 | 反模式（禁止） | 判据（锚点） |
|---|---|---|
| **Z1 只增不减** | 不断新增门禁脚本，无退役机制 | 人工：新增治理资产须同轮登记退役对价；死重（零调用点）由调用点扫描识别（`human`） |
| **Z2 自指定级** | 用治理自指指标（`governance_landing_ratio` 等）决定定级或阻断交付 | 定级判据不含治理自指指标（原 `check_vibe_l5.sh` P11 已移除）；治理指标仅入 `vibe_metrics.sh --assert` 观察集（`code`） |
| **Z3 多副本复述** | 治理文档手写度量值（漂移后即失真） | 度量值唯一来源 = `.trae/status_snapshot.json`；文档只记时间点证据（`human`） |
| **Z4 治理卡产品** | 治理 job 进入产品发布依赖链 | `deploy.needs` 不含治理自省 job；治理 job 加 `continue-on-error: true`（`code`） |

<!-- GATE-FIRST
谓词: 声明 runnable=true 的治理维度否证通过率 = 100%
门禁脚本: scripts/check_gate_selftest.sh
度量字段: valid_mechanized
-->

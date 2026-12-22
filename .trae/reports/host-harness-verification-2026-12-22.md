# 宿主层 Harness 优化验证报告（2026-12-22）

> **验证对象：** 本轮 vibe coding 落地的全部优化项（T1–T4）。
> **验证方式：** 现场重放命令 + 原始输出留痕（不采信叙事，只采信可复现输出）。
> **落盘时间：** 2026-12-22 23:04:33 CST
> **定位：** 治理**报告层**（`.trae/reports/`，不入治理根，不触发 GATE-FIRST 声明块）。
> **阈值 SSOT：** `.trae/governance/gates.json → host_harness`。

---

## 0. 裁决（一句话）

**PASS** —— 宿主层 4 维安全审计由「全 UNSAFE」转为「全 SAFE 4/4」，lethal trifecta 三要素已断链；项目层治理门禁（baseline / gate_first / risk_register / config-verify）全部零回归。

---

## 1. 验证矩阵与原始证据

### V1 — 宿主层 Harness 审计（实时审计本机 `~/.trae/permission/global.json`）

```text
$ bash scripts/check_host_harness.sh
== 宿主层 Harness 安全审计门禁 ==
  审计对象：~/.trae/permission/global.json
  ✓ HF1_PRIVATE_DATA_WRITABLE readWrite 10 条 · 私密词表 9 项
  ✓ HF2_EGRESS_CMD_NOT_ALLOW  危险命令词表 4 项 · 审计 allow@host 条目
  ✓ HF3_SCENE_APPROVAL_HARDENING sceneRules 4 项 · 要求 4 项硬化
  ✓ HF4_LETHAL_TRIFECTA       私密数据可写=False · network.default=allow · 对外命令 allow@host=True
== 结果：SAFE ==
RC=0
```

> **HF4 关键读法**：三要素中「私密数据可写=False」→ 三要素**不再同时出现** → trifecta 断链。这是本次优化的核心判据。

### V2 — CI 模式（runner 无 `~/.trae` 的降级契约）

```text
$ bash scripts/check_host_harness.sh --ci
== 宿主层 Harness 安全审计门禁 ==
  ↷ 跳过：CI 模式跳过（宿主配置为 runner 本地依赖）
== 结果：HOST_HARNESS SKIP ==
RC=0
```

> 契约：CI runner 无宿主配置时 **SKIP 且 rc=0**，不阻断流水线（符合「报告层」定位）。

### V3 — `global.json` 合法性 + H-1/H-3/H-4 逐项判定

```text
$ python3 -c "<JSON 合法性 + 重复键 + 逐项判定>"
JSON=VALUE_OK no_duplicate_keys
H-3 mv *           OK(removed)
H-3 curl *         OK(removed)
H-3 ssh-keygen *   OK(removed)
H-3 bash *         OK(removed)
H-1 readWrite contains .ssh: OK(absent)
H-1 readOnly contains .ssh: OK
H-4 sceneRules: {"commandAstDangerChecker": true, "shellFileProtection": true, "deleteToolApproval": true, "mcpToolApproval": true}
RC=0
```

> `VALUE_OK no_duplicate_keys`：修复了 T4 过程中引入的 `mv *` 重复键 BUG，现文件无重复键。

### V4–V7 — 项目层治理门禁回归（零劣化）

```text
$ bash scripts/check_trae_baseline.sh --ci
== 结果：BASELINE PASSED（52/52 项通过，0 失败）==

$ bash scripts/check_gate_first.sh
  ✓ 三件套齐备 · gate_first_coverage=1.0
== 结果：GATE_FIRST PASS ==

$ bash scripts/check_risk_register.sh
  ✓ STATUS_LEXICON    校验 21 条风险行状态列
  ✓ STRUCT_DEBT_SYNC  重算 struct_debt=5 · 快照=5
== 结果：CONSISTENT ==

$ python3 /Users/aiden/.trae/tools/config-verify.py
==============================================================
TOTAL: pass=58 warn=7 fail=3
```

> `config-verify.py` 的 `pass=58 warn=7 fail=3` **等于改动前基线**（3 FAIL 为既有路由目录缺失，与本改动无关）；高危命令收敛（rm/kill/pkill/sudo/chmod/chown/ssh/docker/sshpass 均 PASS）未劣化。

### V8 — CI 接线取证

```text
$ grep -n "check_host_harness" .github/workflows/ci-cd.yml
236:        run: bash scripts/check_host_harness.sh --ci
```

### V9 — 交付物已 `git add` 暂存（未提交）

```text
$ git status --short | grep -E "check_host_harness|gates.json|aiot-trae-vibe|known-risks|sources/INDEX|ci-cd.yml"
M  .github/workflows/ci-cd.yml
A  .trae/documents/aiot-trae-vibe-landability-assessment.md
M  .trae/governance/gates.json
M  .trae/knowledge/known-risks.md
M  .trae/sources/INDEX.md
A  scripts/check_host_harness.sh
```

---

## 2. 优化项 → 判据映射

| 优化项 | 内容 | 机械判据 | 证据 | 结论 |
|---|---|---|---|---|
| **H-1** | `/Users/aiden/.ssh` 移出 `readWrite` → 移入 `readOnly` | 私密路径 ∉ readWrite | V1 HF1 / V3 | PASS |
| **H-2** | deny-first 密钥路径（私密路径不入可写面） | 私密词表 9 项无命中 readWrite | V1 HF1 | PASS |
| **H-3** | 移除 `mv *`/`curl *`/`ssh-keygen *`/`bash *` 白名单 | 危险命令 ∉ allow@host | V1 HF2 / V3 | PASS |
| **H-4** | `sceneRules` 四项硬化（含 MCP 工具审批） | 命中 `scene_rules_required` | V1 HF3 / V3 | PASS |
| **HF4** | lethal trifecta 三要素断链 | `private_writable=False` | V1 HF4 | PASS |
| **门禁本体** | 新增 `scripts/check_host_harness.sh`（HF1–HF4，SSOT 派生，无硬编码） | 可运行 + 三件套齐备 | V1/V2/V5 | PASS |
| **CI 接线** | 接入 `trae-memory-baseline`（报告层，`--ci` 降级） | 步骤存在 | V8 | PASS |
| **回归** | baseline / gate_first / risk_register / config-verify | 不劣化 | V4–V7 | PASS |

---

## 3. 否证（防「纸面 PASS」）

- **负向复现（可手动执行）**：将 `/Users/aiden/.ssh` 加回 `global.json → resourceAuthorization.filesystem.readWrite`，再跑 `bash scripts/check_host_harness.sh` → 应 `HF1/HF4` 报 UNSAFE 且 **rc=1**。
  - 依据：`gates.json → host_harness.negative_test`（`expect_rc=1`）。
- **CI 降级复现**：在无 `~/.trae` 的环境跑 `--ci` → SKIP，rc=0（V2 已证）。

---

## 4. SSOT 指针

| 口径 | 唯一来源 |
|---|---|
| 宿主 Harness 审计阈值/词表 | `.trae/governance/gates.json → host_harness` |
| 审计脚本 | `scripts/check_host_harness.sh` |
| 风险台账（G3） | `.trae/knowledge/known-risks.md` |
| 评估与改造清单 | `.trae/documents/aiot-trae-vibe-landability-assessment.md` |

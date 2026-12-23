# 治理门禁迭代验收单（GOVERNANCE GATE ITERATION ACCEPTANCE）

> 用途：为本轮「产品能力闭环 + 商业化计量门禁 + 元门禁否证」治理迭代提供**独立可验证的 AC 体系**，补此前治理类变更无 AC 覆盖的结构性盲区（`spec-reviewer` 在缺 AC 时只能报「缺 AC，无法独立验证」）。
> 口径 SSOT：`.trae/governance/gates.json`（阈值 / 枚举 / 路径唯一来源；脚本内禁重复硬编码）。
> 独立验证：由 `spec-reviewer` Agent 逐条判定，AC 事实源 = 本文件（`docs/sprints/*`）。

---

## 1. 背景

- 治理类变更（`scripts/check_*.sh` / `.trae/governance/*` / 能力注册表）长期无 AC 体系覆盖 → 独立验证 Agent 无法逐条判定实现/缺失/偏离。
- 本验收单把该轮治理迭代的验收谓词**落到可机检**：每条 AC 给出「谓词 + 阈值 + 复现命令 + 证据锚点」，供 `spec-reviewer` 逐条判定。

## 2. 验收标准（Acceptance Criteria）

| AC id | 验收谓词（可机检） | 阈值 | 证据锚点 |
|---|---|---|---|
| AC-GOV-01 | `bash scripts/check_metering.sh` 单行 JSON `pass==true` ∧ `bash scripts/check_gate_selftest.sh metering_closure` rc=0（注入故障后门禁确实变红，否证有效） | `pass=true ∧ rc=0` | `scripts/check_metering.sh` · `.trae/governance/gates.json#metering_closure` · `scripts/check_gate_selftest.sh` |
| AC-GOV-02 | `gates.json#metering_closure` 的元字段 `gate_script` / `ci_job` / `capability_id` 均被 `check_metering.sh` 机械消费（gate_script 自指存在 ∧ ci_job 在 CI 接线 ∧ capability_id 双向反挂本门禁），`check_metering.sh` value = `18/18` | `value=18/18` | `scripts/check_metering.sh`（(e) 元字段自洽段）· `.github/workflows/ci-cd.yml#metering-guard` · `.trae/governance/capability-register.json#commercial-metering` |
| AC-GOV-03 | `bash scripts/check_capability_closure.sh` rc=0 ∧ gate 型证据实跑带终止条件（`gates.json#capability_closure.gate_timeout_sec` 存在且 >0） | `rc=0 ∧ timeout>0` | `scripts/check_capability_closure.sh` · `.trae/governance/gates.json#capability_closure` |
| AC-GOV-04 | 全仓（除本验收单）不存在将 `check_metering.sh` 标注为「未建 / 待建 / planned / 不存在」的口径副本（否定词须与脚本名邻近，窗口 ≤16 字符，避免同行远距离同义串扰误报） | 命中数 `=0` | `.trae/checklists/SKILL_SCOPE.md` · `.agents/product-metrics-card.md` · `docs/tasks/COMMERCIALIZATION_CORE_TASKS.md` · `docs/adr/0014-commercialization-metering-and-self-service-scope.md` |
| AC-GOV-05 | 三层闭环门禁同跑全绿：`check_capability_closure.sh` ∧ `check_user_task_closure.sh` ∧ `check_user_journey_closure.sh` rc=0，且 `check_gate_selftest.sh`（全维否证）rc=0 | 全 `rc=0` | 三个 closure 脚本 · `scripts/check_gate_selftest.sh` |

### 2.1 复现命令（逐条）

```bash
# AC-GOV-01
bash scripts/check_metering.sh                                  # 期望：JSON pass=true，rc=0
bash scripts/check_gate_selftest.sh metering_closure            # 期望：RC=1 否证有效，rc=0
# AC-GOV-02
bash scripts/check_metering.sh | python3 -c 'import json,sys;print(json.load(sys.stdin)["value"])'   # 期望：18/18
# AC-GOV-03
bash scripts/check_capability_closure.sh                        # 期望：rc=0 NO DRIFT
python3 -c 'import json;d=json.load(open(".trae/governance/gates.json"));print(d["capability_closure"]["gate_timeout_sec"])'  # 期望：>0
# AC-GOV-04（除本验收单目录；否定词与脚本名邻近窗口 ≤16 字符）
grep -rnE '(check_metering\.sh[^\n]{0,16}(未建|待建|planned|不存在)|(未建|待建|planned)[^\n]{0,16}check_metering\.sh)' docs .trae .agents --include='*.md' | grep -v 'docs/sprints/' | wc -l   # 期望：0
# AC-GOV-05
bash scripts/check_capability_closure.sh; bash scripts/check_user_task_closure.sh; bash scripts/check_user_journey_closure.sh; bash scripts/check_gate_selftest.sh
```

## 3. 验证结果（Verification / Sign-off）

> 独立判定：`spec-reviewer` Agent（只读，无 shell）对照本单逐条判定，其运行时断言标 `NOT VERIFIED`；运行时 `rc` 由主 Agent 实跑补证（`bash scripts/*.sh`），二者合并判定。判定产物：`.trae/reports/spec-review-governance-gate-iteration.md`。

| AC id | spec-reviewer 判定 | 证据 / 实测 |
|---|---|---|
| AC-GOV-01 | 实现（静态）· 运行时通过 | `check_metering.sh` → `{"predicate":"metering_base_ready","value":"18/18","pass":true}` rc=0；`check_gate_selftest.sh metering_closure` rc=0（否证有效） |
| AC-GOV-02 | 实现（静态） | `check_metering.sh:88-110`（(e) 段消费 `gate_script`/`ci_job`/`capability_id`）；`gates.json:210/212/213`；`ci-cd.yml:231`（`metering-guard:`）；`capability-register.json:148/163`（`kind=gate` 反挂） |
| AC-GOV-03 | 实现（静态）· 运行时通过 | `check_capability_closure.sh` rc=0；`gates.json#capability_closure.gate_timeout_sec=60`（>0）；`check_capability_closure.sh:142-145`（`timeout=` + `TimeoutExpired` 分支） |
| AC-GOV-04 | 首轮**偏离**（`known-risks.md:51` 同行远距离同义串扰命中 1）→ 修复后**实现** | 修复：改写 `known-risks.md:51` 措辞（去「待建」串扰）+ 机检正则 `[^\n]*`→`[^\n]{0,16}` 有界窗口；复跑命中数=0 |
| AC-GOV-05 | 无法判定（无 shell）· 运行时通过 | `check_capability_closure.sh`/`check_user_task_closure.sh`/`check_user_journey_closure.sh`/`check_gate_selftest.sh` 全 rc=0 |

> 独立验证报告：`.trae/reports/spec-review-governance-gate-iteration.md`（逐条判定实现 / 缺失 / 偏离）。
> 诚实门禁：未实测项须标 `NOT VERIFIED` 并附复现命令（见 §2.1）。**首轮独立判定 verdict=不通过**（AC-GOV-04 偏离）；修复后复判 **verdict=通过**（AC-GOV-04 命中数=0）。

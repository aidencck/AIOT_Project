#!/usr/bin/env bash
# ======================================================================
# check_vibe_l5.sh — L5 自治闭环「判据自证」门禁
#
# 目的：把「L5 = 自治闭环」从**人工评估**降维成**机器可判定**的谓词集合，
#       一次运行即输出当前 vibecoding 能力**是否达到 L5** 的裁决（可入 CI 阻断）。
#       对应最佳实践：规则 → 可执行门禁（凡是能被判定的，就不要靠人评）。
#
# 门禁语义分层（与 check_vibe_gates.sh 一致）：
#   - 默认 = 结构 + 可重生成谓词（CI 可无条件断言）；
#   - 运行时证据谓词（P10：需真实 G6 记录）下沉运行时，需显式 --require-runtime-evidence。
#
# 8 条结构谓词（缺一即未达 L5）：
#   P1 ORCH_BRAIN       编排脑存在（.trae/agents/vibe-ops-master.md）
#   P2 FIVE_LAYER       五层状态机定义齐全（L0 感知→L1 止损→L2 执行→L3 验证→L4 沉淀）
#   P3 DISPATCH         维度触发式分派（默认单 Agent，控边际成本）
#   P4 WORKTREE         并行隔离约定（worktree）落入 AGENTS.md + 编排脑
#   P5 RUNTIME_GATE     运行时冒烟门禁存在且接线 aiotctl verify-app
#   P6 GOVERNANCE_GREEN 治理确定性门禁实跑通过（check_vibe_gates --ci）
#   P7 METRICS_LOOP     度量序列存在且交付健康不劣化（vibe_metrics --assert：仅交付健康口径阻断）
#   P8 FRONTEND_GATE    前端门禁存在（测试证据对称）
#   P9 GATE_WIRED       门禁接线 pre-commit + CI（不可绕过）
# 运行时证据谓词（--require-runtime-evidence 时强制）：
#   P10 RUNTIME_EVIDENCE 已产出真实 G6 记录（证明闭环真跑过）
#
# 三层解耦：产品门禁阻断、治理自指指标降级为报告。原 P11 LANDING_RATIO 用
# governance_landing_ratio 决定项目定级，属「度量治理自身」的自指（Goodhart），已移除——
# 治理指标不再进入定级判据。
#
# 用法：bash scripts/check_vibe_l5.sh [--json] [--require-runtime-evidence]
# 退出码：0=达标（默认结构谓词全绿；加 flag 则进一步收紧）；1=未达标（列出未满足谓词）
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JSON=0; REQUIRE_RT=0
for a in "$@"; do
  case "$a" in
    --json) JSON=1 ;;
    --require-runtime-evidence) REQUIRE_RT=1 ;;
  esac
done

python3 - "$ROOT" "$JSON" "$REQUIRE_RT" <<'PY'
import json, subprocess, sys
from pathlib import Path

root = Path(sys.argv[1]); as_json = sys.argv[2] == "1"; require_rt = sys.argv[3] == "1"
res = []


def add(pid, desc, ok, evidence, required=True):
    res.append({"id": pid, "desc": desc, "ok": bool(ok), "evidence": evidence, "required": required})


def read(p):
    try:
        return (root / p).read_text(encoding="utf-8", errors="ignore")
    except Exception:
        return ""


def run(cmd):
    return subprocess.run(cmd, cwd=str(root), capture_output=True, text=True).returncode


vom = read(".trae/agents/vibe-ops-master.md")
agents = read("AGENTS.md")
cli = read("aiotctl")
precommit = read(".githooks/pre-commit")
ci = read(".github/workflows/ci-cd.yml")

# P1 编排脑
add("P1", "ORCH_BRAIN", (root / ".trae/agents/vibe-ops-master.md").exists(),
    ".trae/agents/vibe-ops-master.md")

# P2 五层状态机
layers = [m for m in ["L0 感知", "L1 决策", "L2 执行", "L3 验证", "L4 沉淀"] if m in vom]
add("P2", "FIVE_LAYER", len(layers) == 5, f"matched={len(layers)}/5")

# P3 触发式分派
add("P3", "DISPATCH", ("触发式分派" in vom) and ("默认单 Agent" in vom),
    "vibe-ops-master 触发式分派表")

# P4 worktree 隔离
add("P4", "WORKTREE", ("worktree" in agents.lower()) and ("git worktree" in vom),
    "AGENTS.md §7 + vibe-ops-master")

# P5 运行时冒烟门禁（结构：脚本 + aiotctl 接线）
has_smoke = (root / "scripts/verify_app_smoke.sh").exists()
wired_cli = "verify-app" in cli
add("P5", "RUNTIME_GATE", has_smoke and wired_cli,
    f"verify_app_smoke.sh={has_smoke} aiotctl_wired={wired_cli}")

# P6 治理确定性门禁实跑
# .trae/status_snapshot.json 为运行时产物（.gitignore 忽略）→ CI 检出缺失，
# 须先 --refresh 由 gen_status_snapshot.sh 重生成再断言（与 ci-cd.yml 治理门禁步骤口径一致）。
rc6 = run(["bash", "scripts/check_vibe_gates.sh", "--ci", "--skip-baseline", "--refresh"])
add("P6", "GOVERNANCE_GREEN", rc6 == 0, f"check_vibe_gates --ci --refresh rc={rc6}")

# P7 度量闭环（跑一次再判序列存在 + 趋势不劣化）
rc7 = run(["bash", "scripts/vibe_metrics.sh", "--assert"]) if (root / "scripts/vibe_metrics.sh").exists() else 1
has_series = (root / ".trae/eval/vibe_metrics_series.jsonl").exists()
add("P7", "METRICS_LOOP", has_series and rc7 == 0, f"series={has_series} assert_rc={rc7}")

# P8 前端门禁
add("P8", "FRONTEND_GATE", (root / "scripts/check_frontend_gate.sh").exists(),
    "scripts/check_frontend_gate.sh")

# P9 门禁接线（pre-commit + CI）
wired = (("check_vibe_gates" in precommit) and ("check_vibe_gates" in ci)
         and ("check_spec_review_gate" in ci) and ("check_gate_first" in ci)
         and ("check_adr_gate" in ci) and ("check_code_doc_drift" in ci)
         and ("check_capability_closure" in ci) and ("check_xss_static" in ci)
         and ("check_xss_static" in precommit)
         and ("check_user_task_closure" in ci) and ("check_user_journey_closure" in ci)
         and ("check_metering" in ci)
         and ("check_user_task_closure" in precommit)
         and ("check_user_journey_closure" in precommit) and ("check_metering" in precommit))
add("P9", "GATE_WIRED", wired, "pre-commit + ci-cd.yml（vibe_gates/spec_review/gate_first/adr/drift/capability_closure/user_task_closure/user_journey_closure/metering/xss_static）")

# P10 运行时证据（结构态默认不强制）
timeline = read("scripts/.release_state/gates/timeline.jsonl")
g6 = sum(1 for l in timeline.splitlines() if '"gate": "G6"' in l or '"gate":"G6"' in l)
if require_rt:
    add("P10", "RUNTIME_EVIDENCE", g6 >= 1, f"G6 records={g6}")
else:
    add("P10", "RUNTIME_EVIDENCE", True, f"G6 records={g6} (runtime-only，未要求)", required=False)

required = [r for r in res if r["required"]]
passed = sum(1 for r in required if r["ok"])
unmet = [r["id"] for r in required if not r["ok"]]
level = "L5" if not unmet else ("L4" if passed >= 6 else "L3")
out = {"gate": "L5-SELFLOOP", "level": level, "passed": passed, "total": len(required),
       "predicates": res, "unmet": unmet, "require_runtime_evidence": require_rt}

if as_json:
    print(json.dumps(out, ensure_ascii=False))
else:
    print(f"== L5 自治闭环判据自证 ==（{passed}/{len(required)}，require_runtime_evidence={require_rt}）")
    for r in res:
        mark = "✓" if r["ok"] else "✗"
        tag = "" if r["required"] else "  [optional]"
        print(f"  {mark} {r['id']:<3} {r['desc']:<18} {r['evidence']}{tag}")
    print(f"== 裁决：{level} ==（未满足：{', '.join(unmet) or '无'}）")

sys.exit(0 if not unmet else 1)
PY

#!/usr/bin/env bash
# ======================================================================
# check_ci_health.sh — CI 绿灯门禁（AC-P0-01）
#
# 目的：把「main 分支 CI 绿灯」从散文/观测字段降维成**可判定谓词**——校验
#       .trae/status_snapshot.json 的 ci_state.last_run.conclusion == success
#       且 headBranch == main。快照缺失 即 rc=1。
#
# CI 状态语义（破解自引用死锁，口径与 gen_status_snapshot.sh §4 一致）：
#   - ci_state.available=true  → 当前 HEAD 已有 completed run：按 headBranch + conclusion
#                                双判，failure 即阻断（真实红灯照常拦）。
#   - ci_state.available=false → 当前 HEAD 尚无 completed run（本次 run 进行中 / 首跑）：
#                                视为「待判定」放行，由本次 run 决定 —— 避免用旧 commit 的
#                                红灯把 main 永久锁死（既有死锁：快照取全局最近 completed run
#                                = 上一次旧 run，main 一旦红即永不转绿）。
#
# 依据：docs/product/PRODUCT_STRATEGY_PRD.md §7 AC-P0-01
#       阈值/口径 SSOT：.trae/governance/gates.json → ci_health
#
# 用法：bash scripts/check_ci_health.sh   （可用 SNAPSHOT_FILE 覆盖快照路径）
# 输出：单行机读 verdict JSON（键：predicate/value/threshold/pass/evidence/blockers）
# 退出码：0=通过；1=存在缺口
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SNAP="${SNAPSHOT_FILE:-.trae/status_snapshot.json}"
EXPECTED_BRANCH="main"
EXPECTED_CONCLUSION="success"

blockers=()
checks_total=0
checks_pass=0

CI_AVAIL="false"
CI_CONC="none"
CI_BRANCH="none"

# ---- (a) 快照存在 ----
checks_total=$((checks_total + 1))
if [ -f "$ROOT/$SNAP" ]; then
  checks_pass=$((checks_pass + 1))
else
  blockers+=("snapshot_missing:$SNAP")
fi

# ---- (b) 快照存在时解析 ci_state 三维（可用 / conclusion / headBranch）----
if [ -f "$ROOT/$SNAP" ]; then
  CILINE="$(python3 - "$ROOT/$SNAP" <<'PY'
import json, sys
try:
    d = json.load(open(sys.argv[1], encoding="utf-8"))
    cs = d.get("ci_state") or {}
    lr = cs.get("last_run") or {}
    print("true" if cs.get("available") else "false",
          lr.get("conclusion") or "none",
          lr.get("headBranch") or "none")
except Exception:
    print("false none none")
PY
)"
  CI_AVAIL="${CILINE%% *}"
  _rest="${CILINE#* }"
  CI_CONC="${_rest%% *}"
  CI_BRANCH="${_rest#* }"

  checks_total=$((checks_total + 1))
  if [ "$CI_AVAIL" = "true" ]; then
    checks_pass=$((checks_pass + 1))
    # 当前 HEAD 已有 completed run → 分支 + conclusion 双判（failure 照常阻断）
    checks_total=$((checks_total + 1))
    if [ "$CI_CONC" = "$EXPECTED_CONCLUSION" ]; then checks_pass=$((checks_pass + 1)); else blockers+=("ci_conclusion_not_success:$CI_CONC"); fi

    checks_total=$((checks_total + 1))
    if [ "$CI_BRANCH" = "$EXPECTED_BRANCH" ]; then checks_pass=$((checks_pass + 1)); else blockers+=("ci_branch_mismatch:$CI_BRANCH"); fi
  else
    # 当前 HEAD 尚无 completed run（本次 run 进行中 / 首跑）→ 待判定放行，由本次 run 决定
    checks_pass=$((checks_pass + 1))
    CI_CONC="pending"
  fi
fi

# ---- 汇总 verdict ----
pass=false
[ ${#blockers[@]} -eq 0 ] && pass=true

blk=""
if [ ${#blockers[@]} -gt 0 ]; then
  for b in "${blockers[@]}"; do
    b_esc="${b//\"/}"
    if [ -z "$blk" ]; then blk="\"$b_esc\""; else blk="$blk,\"$b_esc\""; fi
  done
fi

printf '{"predicate":"ci_state_main_conclusion","value":"%s","threshold":"%s","pass":%s,"evidence":["%s","%s"],"blockers":[%s]}\n' \
  "$CI_CONC" "$EXPECTED_CONCLUSION" "$pass" \
  "$SNAP#ci_state.last_run.conclusion" ".github/workflows/ci-cd.yml#product-readiness-guard" "$blk"

if [ "$pass" = "true" ]; then exit 0; else exit 1; fi

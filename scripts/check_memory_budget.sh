#!/usr/bin/env bash
# ======================================================================
# check_memory_budget.sh — 客户最小 profile 单节点内存预算门禁（AC-P0-07）
#
# 目的：把「客户最小 profile 单节点业务容器内存上限之和 ≤ 8GB」降维成**可判定谓词**——
#       解析 compose/compose.base.yml（+ 可选 profile overlay）业务服务的
#       deploy.resources.limits.memory，求和后与预算阈值比较；超预算即 rc=1。
#       口径：仅计应用服务（含 limits.memory 者），reservations 不计；默认 profile
#       （observability 为独立 profile，其服务无 memory 上限）。
#
# 依据：docs/product/PRODUCT_STRATEGY_PRD.md §7 AC-P0-07
#       阈值/口径 SSOT：.trae/governance/gates.json → memory_budget（budget_mib=8192）
#
# 用法：bash scripts/check_memory_budget.sh
#       COMPOSE_BASE（默认 compose/compose.base.yml）
#       COMPOSE_PROFILE_FILE（可选，冒号分隔 overlay，后者覆盖前者同服务值）
# 输出：单行机读 verdict JSON（键：predicate/value/threshold/pass/evidence/blockers）
# 退出码：0=通过；1=存在缺口
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BASE="${COMPOSE_BASE:-compose/compose.base.yml}"
BUDGET_MIB="${MEMORY_BUDGET_MIB:-8192}"   # 8 GiB = 8192 MiB

files=("$ROOT/$BASE")
if [ -n "${COMPOSE_PROFILE_FILE:-}" ]; then
  IFS=':' read -r -a _extra <<< "$COMPOSE_PROFILE_FILE"
  for f in "${_extra[@]}"; do
    [ -z "$f" ] && continue
    case "$f" in /*) files+=("$f") ;; *) files+=("$ROOT/$f") ;; esac
  done
fi

# 解析：服务块（2 空格缩进）→ limits.memory（10 空格缩进）；reservations.memory 不计。
AWK_OUT="$(awk '
  /^  [A-Za-z0-9_-]+:[ \t]*$/ { svc=$1; sub(/:$/,"",svc); mode=""; next }
  /^[ \t]*limits:/             { mode="limits"; next }
  /^[ \t]*reservations:/       { mode="reserv"; next }
  /^[ \t]*memory:/ {
    n=0; while (substr($0,n+1,1)==" ") n++
    if (mode=="limits" && n==10) { v=$2; gsub(/[A-Za-z]/,"",v); mem[svc]=v }
  }
  END { tot=0; c=0; for (s in mem) { tot+=mem[s]+0; c++ } printf "%d %d", tot, c }
' "${files[@]}")"

TOTAL_MIB="${AWK_OUT%% *}"
SVC_COUNT="${AWK_OUT#* }"

blockers=()
checks_total=0
checks_pass=0

# ---- (a) 解析到 ≥1 个业务服务内存上限 ----
checks_total=$((checks_total + 1))
if [ "${SVC_COUNT:-0}" -ge 1 ]; then
  checks_pass=$((checks_pass + 1))
else
  blockers+=("no_memory_limits_parsed:$BASE")
fi

# ---- (b) 内存上限之和 ≤ 预算 ----
checks_total=$((checks_total + 1))
if [ "${TOTAL_MIB:-0}" -le "$BUDGET_MIB" ] && [ "${SVC_COUNT:-0}" -ge 1 ]; then
  checks_pass=$((checks_pass + 1))
else
  blockers+=("memory_budget_exceeded:${TOTAL_MIB}MiB>${BUDGET_MIB}MiB(${SVC_COUNT}svc)")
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

printf '{"predicate":"min_profile_memory_leq_budget","value":"%sMiB","threshold":"%sMiB","pass":%s,"evidence":["%s","%s"],"blockers":[%s]}\n' \
  "${TOTAL_MIB:-0}" "$BUDGET_MIB" "$pass" \
  "$BASE#deploy.resources.limits.memory" "business_services=${SVC_COUNT:-0}" "$blk"

if [ "$pass" = "true" ]; then exit 0; else exit 1; fi

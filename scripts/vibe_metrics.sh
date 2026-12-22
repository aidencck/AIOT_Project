#!/usr/bin/env bash
# ======================================================================
# vibe_metrics.sh — L4/L5 度量聚合与趋势门禁
#
# 目的：把「散落的 gate 运行记录」聚合成**可机读、可时序比对**的指标序列，
#       并断言健康/效率指标**不劣化**——落实 vibe-ops-master L4 层
#       「度量目标单调上升」的自我加强闭环（此前只有定义、无落地载体）。
#
# 数据源（均为既有产物，非新造）：
#   - scripts/.release_state/gates/timeline.jsonl   gate 运行序列（gate_summary::emit 落盘）
#   - .trae/status_snapshot.json                    风险库待处理计数（P0/P1/观察）
# 产出：
#   - .trae/eval/vibe_metrics_series.jsonl           指标时序（每轮追加一条）
#
# 用法：
#   bash scripts/vibe_metrics.sh             # 采集本轮指标，追加时序
#   bash scripts/vibe_metrics.sh --assert    # 与上一条时序对比，交付健康劣化即退出码 1
#   bash scripts/vibe_metrics.sh --json      # stdout 仅输出 JSON（人读走 stderr）
# 退出码：0=已采集/未劣化；1=交付健康劣化（--assert）
#
# 三层解耦（与 check_vibe_l5.sh 一致）：
#   阻断集（degraded）= 交付健康口径 {gate_pass_rate, p0_pending}——与产品交付直接相关。
#   观察集（observed）= 治理自指指标 {struct_debt, governance_landing_ratio,
#     governance_depth_ratio, declared_without_adr} + 产品维度观测 {capability_closure_rate}
#     ——「度量治理自身」与「产品健康趋势」仅报告不阻断，防「用治理指标卡住产品交付」。
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ASSERT=0; JSON=0
for a in "$@"; do
  case "$a" in
    --assert) ASSERT=1 ;;
    --json)   JSON=1 ;;
    *) : ;;
  esac
done

python3 - "$ROOT" "$ASSERT" "$JSON" <<'PY'
import json, sys
from datetime import datetime, timezone
from pathlib import Path

root = Path(sys.argv[1])
do_assert = sys.argv[2] == "1"
as_json = sys.argv[3] == "1"

timeline = root / "scripts/.release_state/gates/timeline.jsonl"
series = root / ".trae/eval/vibe_metrics_series.jsonl"
snapshot = root / ".trae/status_snapshot.json"

# --- 聚合 gate 运行序列 ---
records = []
if timeline.exists():
    for line in timeline.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line:
            try:
                records.append(json.loads(line))
            except Exception:
                pass

gates = {}
for r in records:
    g = r.get("gate", "unknown")
    d = gates.setdefault(g, {"total": 0, "passed": 0, "failed": 0, "elapsed_sum": 0.0})
    d["total"] += 1
    if r.get("status") == "passed":
        d["passed"] += 1
    else:
        d["failed"] += 1
    d["elapsed_sum"] += float(r.get("elapsed_sec") or 0)
for d in gates.values():
    d["pass_rate"] = round(d["passed"] / d["total"], 4) if d["total"] else 0.0
    d["avg_elapsed"] = round(d["elapsed_sum"] / d["total"], 2) if d["total"] else 0.0

total = sum(d["total"] for d in gates.values())
passed = sum(d["passed"] for d in gates.values())

# --- 聚合风险库待处理计数 ---
snap = {}
if snapshot.exists():
    try:
        snap = json.loads(snapshot.read_text(encoding="utf-8"))
    except Exception:
        snap = {}

cur = {
    "captured_at": datetime.now(timezone.utc).isoformat(),
    "gate_runs": total,
    "gate_passed": passed,
    "gate_pass_rate": round(passed / total, 4) if total else 0.0,
    "gates": gates,
    "p0_pending": len(snap.get("p0_risks", []) or []),
    "p1_pending": len(snap.get("p1_risks", []) or []),
    "watch": len(snap.get("watch_risks", []) or []),
    # 双北极星（§5.4②）：struct_debt 单调下降 + governance_landing_ratio 单调上升
    "struct_debt": snap.get("struct_debt") if isinstance(snap.get("struct_debt"), int) else None,
    "governance_landing_ratio": snap.get("governance_landing_ratio")
    if isinstance(snap.get("governance_landing_ratio"), (int, float)) else None,
    # F3 锚点深度：code 权重 1.0 / human 权重 0.5，修正「等权谬误」
    "governance_depth_ratio": snap.get("governance_depth_ratio")
    if isinstance(snap.get("governance_depth_ratio"), (int, float)) else None,
    # F4 分母防稀释：declared 快照 + ADR 计数（declared 增加须有 ADR 背书）
    "declared": (snap.get("governance_landing") or {}).get("declared")
    if isinstance(snap.get("governance_landing"), dict) else None,
    "adr_count": snap.get("adr_count") if isinstance(snap.get("adr_count"), int) else None,
    # 产品维度（结果完整性，与治理过程完整性正交）：能力闭环率（closed must_have / must_have 总数）
    "capability_closure_rate": snap.get("capability_closure_rate")
    if isinstance(snap.get("capability_closure_rate"), (int, float)) else None,
    # 执行期发现裁决率（发现→裁决→回写 反馈环的闭合度，防劣化观察项）——不阻断
    "findings_triage_coverage": snap.get("findings_triage_coverage")
    if isinstance(snap.get("findings_triage_coverage"), (int, float)) else None,
}

# --- 读取上一条时序（对比基线）---
prev = None
if series.exists():
    lines = [l for l in series.read_text(encoding="utf-8").splitlines() if l.strip()]
    if lines:
        try:
            prev = json.loads(lines[-1])
        except Exception:
            prev = None

# --- 劣化判定（仅 --assert）---
# 阻断集（BLOCK）= 交付健康口径：gate_pass_rate / p0_pending —— 与产品交付直接相关，劣化即非 0 退出。
# 观察集（OBSERVED）= 治理自指指标（struct_debt / governance_landing_ratio / governance_depth_ratio /
#   declared_without_adr）——「度量治理自身」，属自指（Goodhart 风险），仅报告不阻断（三层解耦）。
degraded = []
observed = []
if do_assert and prev is not None:
    if cur["gate_pass_rate"] < float(prev.get("gate_pass_rate", 0)) - 1e-9:
        degraded.append("gate_pass_rate")
    if cur["p0_pending"] > int(prev.get("p0_pending", 0)):
        degraded.append("p0_pending")
    # 结构债不得上升（仅当两侧均有实测值时判定，避免历史无字段误报）——观察项，不阻断
    pv, cv = prev.get("struct_debt"), cur.get("struct_debt")
    if isinstance(pv, int) and isinstance(cv, int) and cv > pv:
        observed.append("struct_debt")
    # 治理落地度不得下降——观察项，不阻断
    pr, cr = prev.get("governance_landing_ratio"), cur.get("governance_landing_ratio")
    if isinstance(pr, (int, float)) and isinstance(cr, (int, float)) and cr < float(pr) - 1e-9:
        observed.append("governance_landing_ratio")
    # F3：锚点深度不得下降——观察项，不阻断
    pd, cd = prev.get("governance_depth_ratio"), cur.get("governance_depth_ratio")
    if isinstance(pd, (int, float)) and isinstance(cd, (int, float)) and cd < float(pd) - 1e-9:
        observed.append("governance_depth_ratio")
    # F4：declared 分母增加必须有 ADR 背书——观察项，不阻断
    pdec, cdec = prev.get("declared"), cur.get("declared")
    padr, cadr = prev.get("adr_count"), cur.get("adr_count")
    if (isinstance(pdec, int) and isinstance(cdec, int) and cdec > pdec
            and isinstance(padr, int) and isinstance(cadr, int) and cadr <= padr):
        observed.append("declared_without_adr")
    # 产品维度：capability_closure_rate 不得下降（产品能力回退信号）——观察项，不阻断
    pcap, ccap = prev.get("capability_closure_rate"), cur.get("capability_closure_rate")
    if isinstance(pcap, (int, float)) and isinstance(ccap, (int, float)) and ccap < float(pcap) - 1e-9:
        observed.append("capability_closure_rate")
    # 执行期发现裁决率不得下降（反馈环闭合度回退信号）——观察项，不阻断
    pft, cft = prev.get("findings_triage_coverage"), cur.get("findings_triage_coverage")
    if isinstance(pft, (int, float)) and isinstance(cft, (int, float)) and cft < float(pft) - 1e-9:
        observed.append("findings_triage_coverage")

# --- 追加时序 ---
series.parent.mkdir(parents=True, exist_ok=True)
with series.open("a", encoding="utf-8") as f:
    f.write(json.dumps(cur, ensure_ascii=False) + "\n")

out = {
    "gate": "L4-METRICS",
    "status": "degraded" if degraded else "passed",
    "degraded": degraded,
    "observed": observed,
    "asserted": bool(do_assert and prev is not None),
    **cur,
}

if as_json:
    print(json.dumps(out, ensure_ascii=False))
else:
    print("== L4/L5 度量聚合 ==")
    print(f"  gate_runs={cur['gate_runs']} passed={cur['gate_passed']} pass_rate={cur['gate_pass_rate']}")
    for g, d in sorted(gates.items()):
        print(f"    {g:<12} total={d['total']} pass={d['passed']} rate={d['pass_rate']} avg={d['avg_elapsed']}s")
    print(f"  p0_pending={cur['p0_pending']} p1_pending={cur['p1_pending']} watch={cur['watch']}")
    print(f"  [阻断集] gate_pass_rate / p0_pending（交付健康口径：劣化即非 0 退出）")
    print(f"  [观察集] struct_debt={cur['struct_debt']} governance_landing_ratio={cur['governance_landing_ratio']} "
          f"governance_depth_ratio={cur['governance_depth_ratio']} capability_closure_rate={cur['capability_closure_rate']} "
          f"findings_triage_coverage={cur['findings_triage_coverage']}"
          f"（治理自指 + 产品健康：仅报告不阻断）")
    print(f"  declared={cur['declared']} adr_count={cur['adr_count']}（F4 分母防稀释：declared↑ 须 adr_count↑）")
    if prev is not None:
        print(f"  prev ts={prev.get('captured_at')} pass_rate={prev.get('gate_pass_rate')} p0_pending={prev.get('p0_pending')}")
    else:
        print("  prev=None（首个时序点，无对比基线）")
    _obs = f"，观察集劣化（不阻断）：{', '.join(observed)}" if observed else ""
    print(f"== 结果：{'DEGRADED（' + ', '.join(degraded) + '）' if degraded else 'PASSED'}{_obs} ==")

sys.exit(1 if (do_assert and degraded) else 0)
PY

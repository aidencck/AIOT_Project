#!/usr/bin/env bash
#
# gen_status_snapshot.sh — 生成 AIoT 项目进度快照 status_snapshot.json
# 供 vibe-ops-master 编排 Agent 的 L0 感知层读取，避免每轮人工翻文档判断"现在该做什么"。
# 聚合 4 源：known-risks.md（P0/P1 待处理风险）/ 路线图里程碑 / git 状态 / CI 状态（尽力而为）。
#
# 用法：bash scripts/gen_status_snapshot.sh [--output <path>]
# 默认输出：.trae/status_snapshot.json
# 退出码：0=成功生成；1=关键源缺失（known-risks.md）；2=参数错误
#
set -Eeuo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT="${ROOT}/.trae/status_snapshot.json"

# 解析 --output
while [[ $# -gt 0 ]]; do
  case "$1" in
    --output|-o) OUT="$2"; shift 2 ;;
    *) echo "未知参数: $1（用法: bash scripts/gen_status_snapshot.sh [--output <path>]）" >&2; exit 2 ;;
  esac
done

python3 - "$ROOT" "$OUT" <<'PY'
import json, re, subprocess, sys
from datetime import datetime, timezone
from pathlib import Path

root = Path(sys.argv[1])
out = Path(sys.argv[2])

# ---------- 1. 风险库解析（单一事实源：known-risks.md）----------
risks_path = root / ".trae/knowledge/known-risks.md"
if not risks_path.exists():
    print(f"[ERROR] 关键源缺失: {risks_path}", file=sys.stderr)
    sys.exit(1)

risks_md = risks_path.read_text(encoding="utf-8")
risks = {"P0": [], "P1": []}
watch = []   # 「观察 / 已落地但待验证」——非待处理但需持续盯的半成品
struct = []  # 结构性缺口（D 前缀）：struct_debt 北极星的原始条目
current = "P1"
# 结构性缺口的「已解决」状态词（任一命中即视为已消除，不计入 struct_debt）
RESOLVED = ("已修复", "已解决", "已关闭", "已落地", "已完成")
for line in risks_md.splitlines():
    s = line.strip()
    # 段落标题 → 优先级（高危/高优先级=P0；中低危/中优先级=P1；结构性缺口=STRUCT）
    if s.startswith("#") and ("结构" in s or "struct_debt" in s.lower()):
        current = "STRUCT"
    elif s.startswith("###") and ("高危" in s or "P0" in s):
        current = "P0"
    elif s.startswith("###") and ("中低危" in s or "中优先" in s or "P1" in s):
        current = "P1"
    elif s.startswith("##") and "优先级" in s:
        current = "P0" if "P0" in s else ("P1" if "P1" in s else current)
    # 表格行：| R1/D1 | 风险 | 证据 | 止损 | 状态 |
    if s.startswith("|"):
        cells = [c.strip() for c in s.strip("|").split("|")]
        if len(cells) >= 5 and re.match(r"^D\d+$", cells[0]):
            rid, desc, status = cells[0], cells[1], cells[-1]
            struct.append({"id": rid, "desc": desc, "status": status,
                           "resolved": any(k in status for k in RESOLVED)})
        elif len(cells) >= 5 and re.match(r"^[RS]\d+$", cells[0]):
            rid, desc, status = cells[0], cells[1], cells[-1]
            if status.startswith("待处理"):
                risks[current].append({"id": rid, "desc": desc, "status": status})
            elif status.startswith("观察") or ("待" in status and ("验证" in status or "seed" in status.lower() or "确认" in status)):
                watch.append({"id": rid, "desc": desc, "status": status, "priority": current})
            # 其余（已修复/已缓解/已落地且无待验证）过滤

# struct_debt = 未消除的结构性缺口条目数（单调下降即结构在收敛）
struct_debt = sum(1 for d in struct if not d["resolved"])

# ---------- 2. 路线图里程碑（单一事实源：aiot-full-roadmap-plan.md）----------
roadmap_path = root / ".trae/documents/aiot-full-roadmap-plan.md"
quarters = {}
if roadmap_path.exists():
    txt = roadmap_path.read_text(encoding="utf-8")
    for m in re.finditer(r"`(2026Q[34]|2027Q[12])`[:：]\s*([^。\n]+)", txt):
        quarters.setdefault(m.group(1), m.group(2).strip())

now = datetime.now(timezone.utc)
y, mo = now.year, now.month
if y == 2026 and 7 <= mo <= 9:
    cur_q = "2026Q3"
elif y == 2026 and 10 <= mo <= 12:
    cur_q = "2026Q4"
elif y == 2027 and 1 <= mo <= 3:
    cur_q = "2027Q1"
elif y == 2027 and 4 <= mo <= 6:
    cur_q = "2027Q2"
else:
    cur_q = "unknown"
milestone = quarters.get(cur_q, "")
roadmap_milestone = f"{cur_q}: {milestone}" if milestone else cur_q

# ---------- 3. git 状态 ----------
def git(*args):
    r = subprocess.run(["git", "-C", str(root)] + list(args), capture_output=True, text=True)
    return r.stdout.strip()

branch = git("branch", "--show-current")
uncommitted_files = len(git("status", "--porcelain").splitlines())
recent_commit = git("log", "-1", "--format=%h %s")
unmerged_commits = 0
try:
    upstream = git("rev-parse", "--abbrev-ref", "--symbolic-full-name", "@{u}")
    if upstream and not upstream.startswith("fatal"):
        unmerged_commits = len(git("log", "--oneline", f"{upstream}..HEAD").splitlines())
except Exception:
    pass

# ---------- 4. CI 状态（尽力而为，gh 不可用不阻断）----------
# 只取「与当前 HEAD commit 关联」的最近一次 completed run，破解 CI 状态自引用死锁：
#  - 若按「全局最近一次 completed run」采集，新提交运行期间取到的是「上一次（旧 commit）」
#    的 run；一旦 main 曾红，快照永远记录旧红灯 → check_ci_health 永红（死锁）。
#  - 改为按 HEAD 关联采集（--commit HEAD）：HEAD 有自己的 completed run → 如实记录其
#    conclusion/headBranch；HEAD 尚无 completed run（当前 run 进行中 / 首跑）→
#    available=false，交由 check_ci_health 按「待判定」放行，由本次 run 决定，不再误锁。
#  - 再按 workflow 收口（--workflow ci-cd.yml）：门禁 SSOT `gates.json#ci_health.ci_job`
#    = product-readiness-guard（位于 ci-cd.yml），判据 evidence 亦锚定 ci-cd.yml。
#    不过滤时，同 HEAD 上任意 workflow（如 Dependabot「dynamic」依赖提交 run、CodeQL）
#    的结论会按 created 倒序抢占 `--limit 1` 名次 → 真实 CI 红却被无关成功 run 掩盖（假绿）。
#    故采样必须限定到被治理的 workflow 本体。
# 真实红灯仍阻断：HEAD 的 ci-cd.yml completed run = failure 时如实记录，门禁照常判红。
ci_state = {"available": False}
try:
    head_sha = git("rev-parse", "HEAD")
    r = subprocess.run(
        ["gh", "run", "list", "--status", "completed", "--commit", head_sha,
         "--workflow", "ci-cd.yml",
         "--limit", "1", "--json", "conclusion,status,headBranch,headSha"],
        capture_output=True, text=True, timeout=10,
    )
    if r.returncode == 0 and r.stdout.strip():
        runs = json.loads(r.stdout)
        completed = [x for x in runs if x.get("status") == "completed"]
        if completed:
            ci_state = {"available": True, "head_sha": head_sha, "last_run": completed[0]}
except Exception:
    pass

# ---------- 4.5 治理维度北极星（单一事实源：gates.json governance_dimensions）----------
# ①landing_ratio（覆盖率，F1 有效性哨兵）= {mechanized 且 negative_test 有效} / declared
# ②depth_ratio（锚点深度，F3）= Σ权重 / Σ全量权重（anchor=code 1.0 / human 0.5）
gov_path = root / ".trae/governance/gates.json"
gov = {"landing_ratio": None, "depth_ratio": None, "declared": 0, "mechanized": 0,
       "valid_mechanized": 0, "declared_ids": [], "dimensions": []}

def _nt_valid(d):
    nt = d.get("negative_test")
    return (isinstance(nt, dict) and bool(str(nt.get("cmd", "")).strip())
            and isinstance(nt.get("expect_rc"), int))

def _anchor_weight(d):
    return 1.0 if d.get("anchor") == "code" else 0.5

try:
    _g = json.loads(gov_path.read_text(encoding="utf-8"))
    _dims = [d for d in _g.get("governance_dimensions", {}).get("dimensions", []) if d.get("declared")]
    _mech = [d for d in _dims if d.get("mechanized")]
    _eff = [d for d in _mech if _nt_valid(d)]              # F1：无有效否证动作不计入分子
    _w_all = sum(_anchor_weight(d) for d in _dims)
    _w_eff = sum(_anchor_weight(d) for d in _eff)
    gov = {
        "landing_ratio": round(len(_eff) / len(_dims), 4) if _dims else 0.0,
        "depth_ratio": round(_w_eff / _w_all, 4) if _w_all else 0.0,
        "declared": len(_dims),
        "mechanized": len(_mech),
        "valid_mechanized": len(_eff),
        "declared_ids": sorted(d["id"] for d in _dims),    # F4：分母快照，防 declared 稀释
        "dimensions": [{"id": d["id"], "mechanized": bool(d.get("mechanized")),
                        "anchor": d.get("anchor"), "negative_test_ok": _nt_valid(d)} for d in _dims],
    }
except Exception as e:
    print(f"[WARN] 治理维度 SSOT 读取失败（{gov_path}）：{e}", file=sys.stderr)

# ---------- 4.6 ADR 计数（F4 分母防稀释：declared 增加须 ADR 增加）----------
adr_dir = root / "docs/adr"
adr_count = 0
if adr_dir.exists():
    adr_count = len([p for p in adr_dir.glob("*.md") if p.name != "0000-template.md"])

# ---------- 4.7 产品能力闭环率（产品维度，结果完整性，与治理过程完整性正交）----------
# 采集口径 SSOT = check_capability_closure.sh --json（能力注册表 closed ⟺ 任务全勾 ∧ evidence 可达 ∧ matrix=current）。
# 仅报告不阻断（该指标属产品健康观测；门禁本体由 CI capability-closure-guard 阻断不一致）。
cap_closure = {"available": False}
try:
    _r = subprocess.run(["bash", "scripts/check_capability_closure.sh", "--json"],
                        cwd=str(root), capture_output=True, text=True, timeout=30)
    if _r.stdout.strip():
        _c = json.loads(_r.stdout)
        cap_closure = {
            "available": True,
            "rate": _c.get("capability_closure_rate"),
            "must_have_total": _c.get("must_have_total"),
            "must_have_closed": _c.get("must_have_closed"),
            "status": _c.get("status"),
        }
except Exception as e:
    print(f"[WARN] 产品能力闭环率采集失败：{e}", file=sys.stderr)

# ---------- 4.8 执行期发现裁决率（F 行台账，过程/工作机制维度）----------
# 采集口径 SSOT = check_findings_triage.sh --json（已裁决 F 行数 / F 行总数）；
# 治「执行过程中发现的问题没人梳理、不判是否要解决、不回写」的开环。
# 仅报告不阻断（门禁本体由 CI trae-memory-baseline 之 check_findings_triage.sh 阻断）。
findings_triage = {"available": False}
try:
    _r = subprocess.run(["bash", "scripts/check_findings_triage.sh", "--json"],
                        cwd=str(root), capture_output=True, text=True, timeout=30)
    if _r.stdout.strip():
        _f = json.loads(_r.stdout)
        findings_triage = {
            "available": True,
            "coverage": _f.get("findings_triage_coverage"),
            "total": _f.get("total_findings"),
            "triaged": _f.get("triaged_findings"),
            "status": _f.get("status"),
        }
except Exception as e:
    print(f"[WARN] 执行期发现裁决率采集失败：{e}", file=sys.stderr)

# ---------- 4.9 用户任务闭环率（用户可完成动作维度，与能力正交）----------
# 采集口径 SSOT = check_user_task_closure.sh --json（度量 user_task_completion_rate = complete 任务 / 非 frozen 任务）。
# 仅报告不阻断（门禁本体由 CI user-task-closure-guard 阻断不一致）。
task_closure = {"available": False}
try:
    _r = subprocess.run(["bash", "scripts/check_user_task_closure.sh", "--json"],
                        cwd=str(root), capture_output=True, text=True, timeout=30)
    if _r.stdout.strip():
        _t = json.loads(_r.stdout)
        task_closure = {
            "available": True,
            "rate": _t.get("user_task_completion_rate"),
            "total": _t.get("total_tasks"),
            "complete": _t.get("complete_tasks"),
            "frozen": _t.get("frozen_tasks"),
            "must_have_total": _t.get("must_have_total"),
            "must_have_anchored": _t.get("must_have_anchored"),
            "status": _t.get("status"),
        }
except Exception as e:
    print(f"[WARN] 用户任务闭环率采集失败：{e}", file=sys.stderr)

# ---------- 4.10 用户旅程阶段完成率（角色端到端主线维度，与任务/能力正交）----------
# 采集口径 SSOT = check_user_journey_closure.sh --json（度量 journey_stage_completion_rate = complete 阶段 / 非 frozen 阶段）。
# 仅报告不阻断（门禁本体由 CI user-journey-closure-guard 阻断不一致）。
journey_closure = {"available": False}
try:
    _r = subprocess.run(["bash", "scripts/check_user_journey_closure.sh", "--json"],
                        cwd=str(root), capture_output=True, text=True, timeout=30)
    if _r.stdout.strip():
        _j = json.loads(_r.stdout)
        journey_closure = {
            "available": True,
            "rate": _j.get("journey_stage_completion_rate"),
            "total": _j.get("total_stages"),
            "complete": _j.get("complete_stages"),
            "frozen": _j.get("frozen_stages"),
            "must_have_total": _j.get("must_have_total"),
            "must_have_anchored": _j.get("must_have_anchored"),
            "status": _j.get("status"),
        }
except Exception as e:
    print(f"[WARN] 用户旅程阶段完成率采集失败：{e}", file=sys.stderr)

# ---------- 输出 ----------
snapshot = {
    "generated_at": now.isoformat(),
    "branch": branch,
    "roadmap_milestone": roadmap_milestone,
    "p0_risks": risks["P0"],
    "p1_risks": risks["P1"],
    "watch_risks": watch,
    "struct_debt": struct_debt,
    "struct_items": struct,
    "governance_landing_ratio": gov["landing_ratio"],
    "governance_depth_ratio": gov["depth_ratio"],
    "governance_landing": gov,
    "adr_count": adr_count,
    "capability_closure_rate": cap_closure.get("rate"),
    "capability_closure": cap_closure,
    "user_task_closure_rate": task_closure.get("rate"),
    "user_task_closure": task_closure,
    "journey_stage_completion_rate": journey_closure.get("rate"),
    "journey_closure": journey_closure,
    "findings_triage_coverage": findings_triage.get("coverage"),
    "findings_triage": findings_triage,
    "uncommitted_files": uncommitted_files,
    "unmerged_commits": unmerged_commits,
    "recent_commit": recent_commit,
    "ci_state": ci_state,
}

out.parent.mkdir(parents=True, exist_ok=True)
out.write_text(json.dumps(snapshot, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

print(f"[OK] 快照已生成: {out}")
print(f"  分支: {branch} | 里程碑: {roadmap_milestone}")
print(f"  P0 待处理: {len(risks['P0'])} 条 | P1 待处理: {len(risks['P1'])} 条 | 观察/待验证: {len(watch)} 条")
print(f"  结构债 struct_debt: {struct_debt} 条（未消除结构缺口）")
print(f"  治理落地度 governance_landing_ratio: {gov['landing_ratio']}（有效机械化 {gov['valid_mechanized']}/{gov['declared']} 维；mechanized {gov['mechanized']}）")
print(f"  锚点深度 governance_depth_ratio: {gov['depth_ratio']} | ADR 数: {adr_count}")
print(f"  产品能力闭环率 capability_closure_rate: {cap_closure.get('rate')}（must_have {cap_closure.get('must_have_closed')}/{cap_closure.get('must_have_total')}）")
print(f"  用户任务完成率 user_task_closure_rate: {task_closure.get('rate')}（非 frozen {task_closure.get('complete')}/{task_closure.get('total', 0) - task_closure.get('frozen', 0) if task_closure.get('available') else 'n/a'}）")
print(f"  旅程阶段完成率 journey_stage_completion_rate: {journey_closure.get('rate')}（非 frozen {journey_closure.get('complete')}/{journey_closure.get('total', 0) - journey_closure.get('frozen', 0) if journey_closure.get('available') else 'n/a'}）")
print(f"  执行期发现裁决率 findings_triage_coverage: {findings_triage.get('coverage')}（已裁决 {findings_triage.get('triaged')}/{findings_triage.get('total')} 条）")
print(f"  未提交文件: {uncommitted_files} | 未合并提交: {unmerged_commits} | CI: {'可用' if ci_state['available'] else '不可用'}")
PY

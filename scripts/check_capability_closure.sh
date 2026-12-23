#!/usr/bin/env bash
# ======================================================================
# check_capability_closure.sh — 产品能力闭环门禁（产品维度补齐）
#
# 目的：把「产品能力是否闭环」从散文声明降维成**可判定谓词**——以
#       .trae/governance/capability-register.json 为产品能力 SSOT，校验
#       「产品声明（PROJECT_STATUS 任务勾选 / capability-matrix 状态）」与
#       「技术证据（仓库内脚本 / CI job）」三者**互相匹配**，漂移即 RC=1，
#       供 CI 阻断。治『PROJECT_STATUS 勾选但能力未闭环 / 产品声明与技术证据
#       脱节』——门禁绿（过程完整）≠ 产品闭环（结果完整），二者正交。
#
# 判据（口径 SSOT = .trae/governance/gates.json 的 capability_closure 段，
#       脚本内不重复硬编码路径与模式）：
#   C0 SCHEMA      每条能力必备字段（id/name/must_have/closed）齐备
#   C1 TASK_ANCHOR must_have 能力必须锚定 ≥1 个 PROJECT_STATUS 任务号
#   C2 TASK_REF    引用的任务号必须真实存在于 PROJECT_STATUS（防悬空引用）
#   C3 CLOSURE     closed ⟺ 全部 tasks 已勾选；partial ⟺ 部分勾选；二者互斥
#   C4 EVIDENCE    closed ⟹ evidence ≥1 且全部可达；任意列出的 evidence 均须可达
#   C5 MATRIX      matrix_key 存在 ⟹ 状态与 closed 一致（current ⟺ closed=true）
#   C6 COVERAGE    PROJECT_STATUS 中所有已勾选任务必须被 ≥1 能力覆盖（无静默完成）
#   C7 MUST_HAVE_OPEN  must_have=true 且 closed=false ⟹ 交付必备能力开环 → DRIFT（拒入，
#                  报错含能力名 + why_open 摘要 + 从 user-task-register 反查的锚定任务 id）
#   C8 WHY_OPEN    closed=true ⟹ 不得残留 why_open（防『翻转闭环后文案漂移未清』的
#                  声明矛盾：能力已闭环却仍写未闭环原因）
#
# 证据三型（口径 SSOT = gates.json → capability_closure.evidence_kinds）：
#   file   仓库内文件可达
#   ci_job .github/workflows/ci-cd.yml 存在该 job
#   gate   守护门禁脚本实跑 rc==0（把能力闭环与机械门禁绑定，证据从『文件在』升为『门禁过』）；
#          实跑带终止条件 timeout = gates.json → capability_closure.gate_timeout_sec（默认 60s），
#          防「守护门禁脚本挂死」无界阻塞能力门禁（门禁自身须有界）
#
# 度量：capability_closure_rate = closed 且 must_have 的能力数 / must_have 能力总数
#
# 用法：bash scripts/check_capability_closure.sh [--json]
# 退出码：0=无漂移；1=存在漂移；2=SSOT/注册表错误
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JSON=0
for a in "$@"; do
  case "$a" in
    --json) JSON=1 ;;
    *) echo "未知参数: $a（用法: bash scripts/check_capability_closure.sh [--json]）" >&2; exit 2 ;;
  esac
done

python3 - "$ROOT" "$JSON" <<'PY'
import json, re, subprocess, sys
from pathlib import Path

root = Path(sys.argv[1]); as_json = sys.argv[2] == "1"

try:
    gates = json.loads((root / ".trae/governance/gates.json").read_text(encoding="utf-8"))
    cfg = gates.get("capability_closure") or {}
    reg_rel = cfg.get("register", ".trae/governance/capability-register.json")
    reg = json.loads((root / reg_rel).read_text(encoding="utf-8"))
except Exception as e:
    print(f"[ERROR] SSOT/注册表读取失败：{e}", file=sys.stderr); sys.exit(2)

caps = reg.get("capabilities", [])
drift = []          # (dim, message)
dims = {d: [] for d in ("SCHEMA", "TASK_ANCHOR", "TASK_REF", "CLOSURE",
                        "EVIDENCE", "MATRIX", "COVERAGE", "MUST_HAVE_OPEN", "WHY_OPEN")}

# ---------- user-task-register 反查表（capability id -> [task ids]，文件不存在则跳过） ----------
task_lookup = {}
ut_rel = (cfg.get("user_task_register")
          or (gates.get("user_task_closure") or {}).get("register")
          or ".trae/governance/user-task-register.json")
ut_path = root / ut_rel
if ut_path.exists():
    try:
        ut = json.loads(ut_path.read_text(encoding="utf-8"))
        for t in ut.get("tasks", []):
            c = t.get("capability", "")
            if c:
                task_lookup.setdefault(c, []).append(t.get("id", "?"))
    except Exception:
        task_lookup = {}

# ---------- 解析 PROJECT_STATUS 任务勾选 ----------
status_file = root / cfg.get("status_file", "docs/PROJECT_STATUS.md")
task_rx = re.compile(cfg.get("task_pattern", r"[*\-]\s*\[([ xX])\]\s*\*\*任务\s*(\d+\.\d+)"))
tasks = {}   # id -> done(bool)
if status_file.exists():
    for ln in status_file.read_text(encoding="utf-8").splitlines():
        m = task_rx.search(ln)
        if m:
            tasks[m.group(2)] = m.group(1).lower() == "x"
else:
    dims["SCHEMA"].append(f"PROJECT_STATUS 缺失：{status_file}")

# ---------- 解析 capability-matrix 状态表 ----------
matrix_file = root / cfg.get("matrix_file", "docs/wiki/capability-matrix.md")
matrix = {}
current_token = cfg.get("matrix_current_token", "current")
matrix_section = cfg.get("matrix_section", "## 当前状态总览")
if matrix_file.exists():
    on = False
    for ln in matrix_file.read_text(encoding="utf-8").splitlines():
        if ln.startswith(matrix_section):
            on = True; continue
        if on and ln.startswith("## "):
            break
        if on and ln.strip().startswith("|"):
            cells = [c.strip() for c in ln.strip().strip("|").split("|")]
            if len(cells) < 3:
                continue
            if cells[0] in ("领域", "") or set(cells[0]) <= set("-: "):
                continue
            matrix[cells[1]] = cells[2]

# ---------- 证据可达性 ----------
ci_txt = ""
ci_path = root / cfg.get("ci_file", ".github/workflows/ci-cd.yml")
if ci_path.exists():
    ci_txt = ci_path.read_text(encoding="utf-8")

# gate 型证据实跑的终止条件（口径 SSOT = gates.json → capability_closure.gate_timeout_sec）：
# 防「守护门禁脚本挂死」阻塞能力门禁（无界等待 = 门禁自身失去终止条件 → 边界缺口）
gate_timeout = int(cfg.get("gate_timeout_sec", 60))


def evidence_reachable(ev):
    kind, ref = ev.get("kind"), ev.get("ref", "")
    if not ref:
        return False, "evidence.ref 为空"
    if kind == "ci_job":
        return (f"{ref}:" in ci_txt), (f"CI job 未接线：{ref}" if f"{ref}:" not in ci_txt else "")
    if kind == "file":
        ok = (root / ref).exists()
        return ok, ("" if ok else f"证据文件不存在：{ref}")
    if kind == "gate":
        # 语义升维：能力闭环须由机械门禁守护——实跑门禁脚本，rc==0 才算证据可达
        p = root / ref
        if not p.exists():
            return False, f"守护门禁脚本不存在：{ref}"
        try:
            r = subprocess.run(["bash", str(p)], cwd=str(root), capture_output=True,
                               text=True, timeout=gate_timeout)
        except subprocess.TimeoutExpired:
            return False, f"守护门禁超时（>{gate_timeout}s，无界等待）：{ref}"
        return r.returncode == 0, ("" if r.returncode == 0 else f"守护门禁未通过（rc={r.returncode}）：{ref}")
    return False, f"未知 evidence.kind：{kind}"


# ---------- 逐能力校验 ----------
per_cap = []
covered_tasks = set()
for c in caps:
    cid = c.get("id", "?")
    problems = []

    # C0 SCHEMA
    for k in ("id", "name", "must_have", "closed"):
        if k not in c:
            problems.append(("SCHEMA", f"{cid}: 缺必填字段 {k}"))
    must_have = bool(c.get("must_have"))
    closed = bool(c.get("closed"))
    partial = bool(c.get("partial"))
    ctasks = list(c.get("tasks", []) or [])
    covered_tasks.update(ctasks)

    # C1 TASK_ANCHOR
    if must_have and not ctasks:
        problems.append(("TASK_ANCHOR", f"{cid}: must_have 能力必须锚定 ≥1 个 PROJECT_STATUS 任务号"))

    # C2 TASK_REF
    for t in ctasks:
        if t not in tasks:
            problems.append(("TASK_REF", f"{cid}: 引用任务 {t} 不在 PROJECT_STATUS（悬空引用）"))

    # C3 CLOSURE
    done = [t for t in ctasks if tasks.get(t) is True]
    undone = [t for t in ctasks if tasks.get(t) is False]
    if closed:
        if undone:
            problems.append(("CLOSURE", f"{cid}: closed=true 但任务未完成 {undone}"))
        if partial:
            problems.append(("CLOSURE", f"{cid}: closed 与 partial 互斥，不可同时为真"))
    elif partial:
        if not (done and undone):
            problems.append(("CLOSURE", f"{cid}: partial=true 但任务非『部分完成』（已勾 {done} / 未勾 {undone}）"))
        if not c.get("why_open"):
            problems.append(("CLOSURE", f"{cid}: partial 能力须给出 why_open 说明未闭环原因"))
    else:
        if done:
            problems.append(("CLOSURE", f"{cid}: closed=false 但已有任务被勾选 {done} → 应标 partial=true 或补全闭环"))

    # C4 EVIDENCE
    evs = c.get("evidence", []) or []
    for ev in evs:
        ok, why = evidence_reachable(ev)
        if not ok:
            problems.append(("EVIDENCE", f"{cid}: {why}"))
    if closed and not evs:
        problems.append(("EVIDENCE", f"{cid}: closed=true 但无 evidence（能力闭环必须挂可达技术证据）"))

    # C5 MATRIX
    mk = c.get("matrix_key", "")
    if mk:
        if mk not in matrix:
            problems.append(("MATRIX", f"{cid}: matrix_key『{mk}』不在 capability-matrix 状态表"))
        else:
            st = matrix[mk]
            if (st == current_token) != closed:
                problems.append(("MATRIX",
                                 f"{cid}: matrix『{mk}』状态={st} 与 closed={closed} 不一致"
                                 f"（{current_token} ⟺ closed=true）"))

    # C8 WHY_OPEN：closed 能力不得残留 why_open（防『翻转闭环后文案漂移未清』的声明矛盾）
    wo = (c.get("why_open") or "").strip()
    if closed and wo:
        problems.append(("WHY_OPEN",
                         f"{cid}: closed=true 但残留 why_open（能力已闭环却仍写未闭环原因 → 声明矛盾，"
                         f"翻转闭环时须清除）：{(wo[:60] + '…') if len(wo) > 60 else wo}"))

    # C7 MUST_HAVE_OPEN（must_have 开环 → 交付门禁拒入）
    if must_have and not closed:
        why = (c.get("why_open") or "").strip()
        why_s = (why[:80] + "…") if len(why) > 80 else (why or "未给出")
        anchored = task_lookup.get(cid, [])
        anchor_s = ("锚定用户任务 " + "/".join(anchored)) if anchored else "无用户任务锚定"
        problems.append(("MUST_HAVE_OPEN",
                         f"{cid}: must_have=true 但 closed=false → 交付必备能力开环（why_open：{why_s}；{anchor_s}）"))

    for dim, msg in problems:
        dims[dim].append(msg)
    per_cap.append({"id": cid, "must_have": must_have, "closed": closed,
                    "partial": partial, "ok": not problems, "problems": [m for _, m in problems]})

# ---------- C6 COVERAGE ----------
done_all = {t for t, d in tasks.items() if d}
uncovered = sorted(done_all - covered_tasks)
for t in uncovered:
    dims["COVERAGE"].append(f"PROJECT_STATUS 任务 {t} 已勾选但未被任何能力登记（静默完成 → 须登记进能力注册表）")

# ---------- 度量 ----------
mh = [c for c in per_cap if c["must_have"]]
mh_closed = [c for c in mh if c["closed"]]
rate = round(len(mh_closed) / len(mh), 4) if mh else 1.0

failed = {d: v for d, v in dims.items() if v}
out_dims = [{"id": d, "ok": not v, "detail": f"问题 {len(v)} 项", "drift": v} for d, v in dims.items()]

if as_json:
    print(json.dumps({
        "gate": "CAPABILITY_CLOSURE",
        "status": "failed" if failed else "passed",
        "capability_closure_rate": rate,
        "must_have_total": len(mh),
        "must_have_closed": len(mh_closed),
        "dimensions": out_dims,
        "capabilities": per_cap,
    }, ensure_ascii=False, indent=2))
else:
    print("== 产品能力闭环门禁（产品维度补齐）==")
    print(f"  注册表：{reg_rel} · 能力 {len(caps)} 项（must_have {len(mh)}）")
    print(f"  must_have 闭环率 capability_closure_rate = {rate}（{len(mh_closed)}/{len(mh)}）")
    for d in out_dims:
        print(f"  {'✓' if d['ok'] else '✗'} {d['id']:<11} {d['detail']}")
        for x in d["drift"]:
            print(f"      - {x}")
    print(f"== 结果：{'NO DRIFT' if not failed else 'DRIFT DETECTED（%d 维）' % len(failed)} ==")

sys.exit(1 if failed else 0)
PY

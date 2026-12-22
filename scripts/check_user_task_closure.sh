#!/usr/bin/env bash
# ======================================================================
# check_user_task_closure.sh — 用户任务闭环门禁（用户任务维度补齐）
#
# 目的：把「用户任务是否可从入口走到结果」从散文降维成**可判定谓词**——
#       以 .trae/governance/user-task-register.json 为用户任务 SSOT，校验
#       「入口可达（前端视图 / 路由 / 后端端点）」「技术证据可达（测试脚本 /
#       CI job / 文档）」「状态自洽（complete⟹证据+入口；open/missing⟹gap；
#       frozen⟹依据）」三层互相匹配，漂移即 RC=1，供 CI 阻断。治三类任务级
#       缺陷：①有后端无前端入口 ②有入口无结果回执（开环）③AC 勾选与实现不符。
#       与 capability_closure（产品能力维度）同级正交：能力=产品可交付单元，
#       用户任务=用户可完成动作。
#
# 判据（口径 SSOT = .trae/governance/gates.json 的 user_task_closure 段，
#       脚本内不重复硬编码路径/枚举/前缀）：
#   T0 SCHEMA   每条任务必备字段齐备（id/name/role/domain/entry/status/capability/evidence）
#               且 domain/status/entry.kind 命中枚举
#   T1 EVIDENCE test_file|script|doc 校验文件存在；ci_job 校验 ci-cd.yml 存在该 job
#   T2 ENTRY    ui 校验视图/路由文件存在；api 校验 `METHOD /path` 存在于 api_endpoints.json
#   T3 STATUS   complete⟹evidence≥1 且 entry 可达；partial⟹evidence≥1 且 gap；
#               open/missing⟹必须有 gap；frozen⟹frozen_ref 命中 planned=true 能力或指向存在的 ADR
#   T4 COVERAGE 每个 must_have 能力被 ≥1 任务锚定（task.capability 命中）
#   T5 ORPHAN   所有非内部端点被 ≥1 任务覆盖（无静默端点）
#
# 度量：user_task_completion_rate = status=complete 任务数 / 非 frozen 任务数
#
# 用法：bash scripts/check_user_task_closure.sh [--json]
# 退出码：0=无漂移；1=存在漂移；2=SSOT/注册表错误
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JSON=0
for a in "$@"; do
  case "$a" in
    --json) JSON=1 ;;
    *) echo "未知参数: $a（用法: bash scripts/check_user_task_closure.sh [--json]）" >&2; exit 2 ;;
  esac
done

python3 - "$ROOT" "$JSON" <<'PY'
import json, sys
from pathlib import Path

root = Path(sys.argv[1]); as_json = sys.argv[2] == "1"

try:
    gates = json.loads((root / ".trae/governance/gates.json").read_text(encoding="utf-8"))
    cfg = gates.get("user_task_closure") or {}
    reg_rel = cfg.get("register", ".trae/governance/user-task-register.json")
    reg = json.loads((root / reg_rel).read_text(encoding="utf-8"))
    cap_rel = cfg.get("capability_register", ".trae/governance/capability-register.json")
    capreg = json.loads((root / cap_rel).read_text(encoding="utf-8"))
    ep_rel = cfg.get("endpoints", "scripts/lib/api_endpoints.json")
    manifest = json.loads((root / ep_rel).read_text(encoding="utf-8"))
except Exception as e:
    print(f"[ERROR] SSOT/注册表读取失败：{e}", file=sys.stderr); sys.exit(2)

domains = set(cfg.get("domains", []))
statuses = set(cfg.get("statuses", []))
ev_kinds = set(cfg.get("evidence_kinds", []))
required_fields = list(cfg.get("required_fields", []))
internal_prefix = cfg.get("internal_prefix", "/api/v1/internal/")
planned_field = cfg.get("planned_field", "planned")

tasks = reg.get("tasks", [])
dims = {d: [] for d in ("SCHEMA", "EVIDENCE", "ENTRY", "STATUS", "COVERAGE", "ORPHAN")}

# 端点全集（METHOD, path）
endpoints = {(e.get("http_method"), e.get("path")) for e in manifest.get("endpoints", [])}
# 能力 planned 查表 + must_have 清单
cap_planned = {c.get("id"): bool(c.get(planned_field)) for c in capreg.get("capabilities", [])}
must_have_ids = [c.get("id") for c in capreg.get("capabilities", []) if c.get("must_have")]

ci_txt = ""
ci_path = root / cfg.get("ci_file", ".github/workflows/ci-cd.yml")
if ci_path.exists():
    ci_txt = ci_path.read_text(encoding="utf-8")


def file_ok(ref):
    return bool(ref) and (root / ref).exists()


def parse_ref(ref):
    parts = (ref or "").split(None, 1)
    return (parts[0].upper(), parts[1].strip()) if len(parts) == 2 else None


def entry_check(ent):
    if not isinstance(ent, dict):
        return False, "entry 非法"
    kind, ref = ent.get("kind"), ent.get("ref", "")
    if kind == "ui":
        return (file_ok(ref), "" if file_ok(ref) else f"ui 入口文件不存在：{ref}")
    if kind == "api":
        p = parse_ref(ref)
        if not p:
            return False, f"api 入口格式非法（应为 'METHOD /path'）：{ref}"
        return (p in endpoints, "" if p in endpoints else f"api 入口端点不在 manifest：{ref}")
    return False, f"未知 entry.kind：{kind}"


covered = set()          # 任务覆盖到的端点 (METHOD, path)
cap_anchored = set()     # 任务锚定到的能力 id
per_task = []

for t in tasks:
    tid = t.get("id", "?")
    problems = []

    # ---- T0 SCHEMA ----
    for k in required_fields:
        if k not in t:
            problems.append(("SCHEMA", f"{tid}: 缺必填字段 {k}"))
    if t.get("domain") not in domains:
        problems.append(("SCHEMA", f"{tid}: domain 不在枚举：{t.get('domain')}"))
    if t.get("status") not in statuses:
        problems.append(("SCHEMA", f"{tid}: status 不在枚举：{t.get('status')}"))

    ent = t.get("entry")
    ent_ok, ent_why = (False, "entry 缺失或非法")
    if isinstance(ent, dict):
        if ent.get("kind") not in ("ui", "api"):
            problems.append(("SCHEMA", f"{tid}: entry.kind 非法：{ent.get('kind')}"))
        ent_ok, ent_why = entry_check(ent)
    else:
        problems.append(("SCHEMA", f"{tid}: entry 缺失或非法"))

    ev = t.get("evidence")
    if not isinstance(ev, list):
        problems.append(("SCHEMA", f"{tid}: evidence 必须为数组"))
        ev = []

    # ---- T1 EVIDENCE ----
    for e in ev:
        if not isinstance(e, dict):
            problems.append(("EVIDENCE", f"{tid}: evidence 元素非法")); continue
        k, r = e.get("kind"), e.get("ref", "")
        if k not in ev_kinds:
            problems.append(("EVIDENCE", f"{tid}: 未知 evidence.kind：{k}")); continue
        if not r:
            problems.append(("EVIDENCE", f"{tid}: evidence.ref 为空")); continue
        if k == "ci_job":
            if f"{r}:" not in ci_txt:
                problems.append(("EVIDENCE", f"{tid}: CI job 未接线：{r}"))
        elif not file_ok(r):
            problems.append(("EVIDENCE", f"{tid}: 证据文件不存在（{k}）：{r}"))

    # ---- T2 ENTRY ----
    if isinstance(ent, dict) and ent.get("kind") in ("ui", "api") and not ent_ok:
        problems.append(("ENTRY", f"{tid}: {ent_why}"))
    eapi = t.get("entry_api")
    if eapi is not None:
        if not isinstance(eapi, dict) or eapi.get("kind") != "api":
            problems.append(("ENTRY", f"{tid}: entry_api 必须为 api 类型"))
        else:
            ok2, why2 = entry_check(eapi)
            if not ok2:
                problems.append(("ENTRY", f"{tid}: entry_api {why2}"))

    # 端点覆盖收集
    for cand in (ent, eapi):
        if isinstance(cand, dict) and cand.get("kind") == "api":
            p = parse_ref(cand.get("ref", ""))
            if p:
                covered.add(p)

    cap = t.get("capability", "")
    if cap:
        cap_anchored.add(cap)

    # ---- T3 STATUS ----
    st, gap = t.get("status"), (t.get("gap") or "").strip()
    if st == "complete":
        if len(ev) < 1:
            problems.append(("STATUS", f"{tid}: complete 但无 evidence"))
        if not ent_ok:
            problems.append(("STATUS", f"{tid}: complete 但 entry 不可达"))
    elif st == "partial":
        if len(ev) < 1:
            problems.append(("STATUS", f"{tid}: partial 但无 evidence"))
        if not gap:
            problems.append(("STATUS", f"{tid}: partial 须给出 gap 说明缺失部分"))
    elif st in ("open", "missing"):
        if not gap:
            problems.append(("STATUS", f"{tid}: {st} 须给出 gap 说明未闭环原因"))
    elif st == "frozen":
        fr = (t.get("frozen_ref") or "").strip()
        if not fr:
            problems.append(("STATUS", f"{tid}: frozen 须给出 frozen_ref（planned 能力 id 或 ADR 路径）"))
        elif fr in cap_planned:
            if not cap_planned[fr]:
                problems.append(("STATUS", f"{tid}: frozen_ref 能力 {fr} 非 {planned_field}=true"))
        elif fr.endswith(".md") and file_ok(fr):
            pass
        else:
            problems.append(("STATUS", f"{tid}: frozen_ref 无法解析（非 planned 能力 id 亦非存在的 ADR）：{fr}"))

    for dim, msg in problems:
        dims[dim].append(msg)
    per_task.append({"id": tid, "status": st, "capability": cap,
                     "ok": not problems, "problems": [m for _, m in problems]})

# ---- T4 COVERAGE ----
for cid in must_have_ids:
    if cid not in cap_anchored:
        dims["COVERAGE"].append(f"must_have 能力 {cid} 未被任何用户任务锚定（task.capability 未命中）")

# ---- T5 ORPHAN ----
non_internal = sorted({(e.get("http_method"), e.get("path"))
                       for e in manifest.get("endpoints", [])
                       if not (e.get("path") or "").startswith(internal_prefix)})
orphan = [(m, p) for (m, p) in non_internal if (m, p) not in covered]
for m, p in orphan:
    dims["ORPHAN"].append(f"非内部端点未被任何用户任务覆盖：{m} {p}")

# ---- 度量 ----
non_frozen = [t for t in per_task if t["status"] != "frozen"]
complete_n = [t for t in per_task if t["status"] == "complete"]
rate = round(len(complete_n) / len(non_frozen), 4) if non_frozen else 1.0

failed = {d: v for d, v in dims.items() if v}
out_dims = [{"id": d, "ok": not v, "detail": f"问题 {len(v)} 项", "drift": v} for d, v in dims.items()]

if as_json:
    print(json.dumps({
        "gate": "USER_TASK_CLOSURE",
        "status": "failed" if failed else "passed",
        "user_task_completion_rate": rate,
        "total_tasks": len(per_task),
        "frozen_tasks": len(per_task) - len(non_frozen),
        "complete_tasks": len(complete_n),
        "non_internal_endpoints": len(non_internal),
        "orphan_endpoints": len(orphan),
        "must_have_total": len(must_have_ids),
        "must_have_anchored": len([c for c in must_have_ids if c in cap_anchored]),
        "dimensions": out_dims,
        "tasks": per_task,
    }, ensure_ascii=False, indent=2))
else:
    print("== 用户任务闭环门禁（用户任务维度补齐）==")
    print(f"  注册表：{reg_rel} · 任务 {len(per_task)} 项（frozen {len(per_task) - len(non_frozen)}）")
    print(f"  用户任务完成率 user_task_completion_rate = {rate}（{len(complete_n)}/{len(non_frozen)}，非 frozen）")
    print(f"  非内部端点覆盖 {len(non_internal) - len(orphan)}/{len(non_internal)} · must_have 锚定 {len([c for c in must_have_ids if c in cap_anchored])}/{len(must_have_ids)}")
    for d in out_dims:
        print(f"  {'✓' if d['ok'] else '✗'} {d['id']:<9} {d['detail']}")
        for x in d["drift"]:
            print(f"      - {x}")
    print(f"== 结果：{'NO DRIFT' if not failed else 'DRIFT DETECTED（%d 维）' % len(failed)} ==")

sys.exit(1 if failed else 0)
PY

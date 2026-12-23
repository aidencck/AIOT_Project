#!/usr/bin/env bash
# ======================================================================
# check_user_journey_closure.sh — 用户旅程闭环门禁（用户旅程维度补齐）
#
# 目的：把「用户从触发到结果是否端到端走通」从散文降维成**可判定谓词**——
#       以 .trae/governance/user-journey-register.json 为用户旅程 SSOT，校验
#       「角色主线（persona）→ 阶段 → (用户任务 ∧ 产品能力) → 阶段级功能验收」
#       四层互相匹配，漂移即 RC=1，供 CI 阻断。治三类旅程级缺陷：①旅程阶段
#       引用了不存在的用户任务/能力（悬空引用）②阶段级功能验收不可度量（无
#       谓词/度量/阈值/复现命令）③阶段状态与所绑任务/能力实况不符（虚报走通）。
#       与 capability_closure / user_task_closure 三级正交，构成产品维度补齐三层：
#       能力=产品可交付单元，用户任务=用户可完成动作，用户旅程=角色端到端主线。
#
# 判据（口径 SSOT = .trae/governance/gates.json 的 user_journey_closure 段，
#       脚本内不重复硬编码路径/枚举/前缀）：
#   J0 SCHEMA    每条旅程必备字段齐备（id/persona/name/goal/stages）且 persona 命中枚举；
#                每阶段必备字段齐备（id/name/tasks/capabilities/status/acceptance）且 status 命中枚举；
#                acceptance 齐备（predicate/metric/threshold/verify_cmd）
#   J1 TASK_REF  阶段引用的每个 task id 存在于 user-task-register
#   J2 CAP_REF   阶段引用的每个 capability id 存在于 capability-register
#   J3 ACCEPTANCE acceptance.verify_cmd 引用的文件型 token 在仓库可达
#   J4 COVERAGE  每个非 frozen 用户任务被 ≥1 阶段覆盖 ∧ 每个 must_have 能力被 ≥1 阶段锚定
#   J5 STAGE_STATE complete⟹所绑任务全 complete ∧ 所绑能力全 closed；partial/open⟹gap；
#                 frozen⟹frozen_ref 命中 planned=true 能力或存在 ADR
#
# 度量：journey_stage_completion_rate = status=complete 阶段数 / 非 frozen 阶段数
#
# 用法：bash scripts/check_user_journey_closure.sh [--json]
# 退出码：0=无漂移；1=存在漂移；2=SSOT/注册表错误
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JSON=0
for a in "$@"; do
  case "$a" in
    --json) JSON=1 ;;
    *) echo "未知参数: $a（用法: bash scripts/check_user_journey_closure.sh [--json]）" >&2; exit 2 ;;
  esac
done

python3 - "$ROOT" "$JSON" <<'PY'
import json, re, sys
from pathlib import Path

root = Path(sys.argv[1]); as_json = sys.argv[2] == "1"

try:
    gates = json.loads((root / ".trae/governance/gates.json").read_text(encoding="utf-8"))
    cfg = gates.get("user_journey_closure") or {}
    jrel = cfg.get("register", ".trae/governance/user-journey-register.json")
    jreg = json.loads((root / jrel).read_text(encoding="utf-8"))
    treg = json.loads((root / cfg.get("user_task_register", ".trae/governance/user-task-register.json")).read_text(encoding="utf-8"))
    creg = json.loads((root / cfg.get("capability_register", ".trae/governance/capability-register.json")).read_text(encoding="utf-8"))
except Exception as e:
    print(f"[ERROR] SSOT/注册表读取失败：{e}", file=sys.stderr); sys.exit(2)

personas = set(cfg.get("personas", []))
statuses = set(cfg.get("statuses", []))
req_journey = list(cfg.get("required_journey_fields", []))
req_stage = list(cfg.get("required_stage_fields", []))
req_acc = list(cfg.get("required_acceptance_fields", []))
path_re = re.compile(cfg.get("path_token_regex", r"^[\w./*-]+\.(sh|py|json|ya?ml|md)$"))
planned_field = cfg.get("planned_field", "planned")

task_status = {t.get("id"): t.get("status") for t in treg.get("tasks", [])}
cap_closed = {c.get("id"): bool(c.get("closed")) for c in creg.get("capabilities", [])}
cap_planned = {c.get("id"): bool(c.get(planned_field)) for c in creg.get("capabilities", [])}
must_have_ids = [c.get("id") for c in creg.get("capabilities", []) if c.get("must_have")]
non_frozen_task_ids = {t.get("id") for t in treg.get("tasks", []) if t.get("status") != "frozen"}

dims = {d: [] for d in ("SCHEMA", "TASK_REF", "CAP_REF", "ACCEPTANCE", "COVERAGE", "STAGE_STATE")}


def file_ok(ref):
    return bool(ref) and (root / ref).exists()


covered_tasks = set()
anchored_caps = set()
per_stage = []

for j in jreg.get("journeys", []):
    jid = j.get("id", "?")
    for k in req_journey:
        if k not in j:
            dims["SCHEMA"].append(f"{jid}: 缺必填字段 {k}")
    if j.get("persona") not in personas:
        dims["SCHEMA"].append(f"{jid}: persona 不在枚举：{j.get('persona')}")
    stages = j.get("stages")
    if not isinstance(stages, list) or not stages:
        dims["SCHEMA"].append(f"{jid}: stages 缺失或为空")
        continue
    for st in stages:
        sid = f"{jid}/{st.get('id', '?')}"
        problems = []
        for k in req_stage:
            if k not in st:
                problems.append(("SCHEMA", f"{sid}: 缺必填字段 {k}"))
        st_status = st.get("status")
        if st_status not in statuses:
            problems.append(("SCHEMA", f"{sid}: status 不在枚举：{st_status}"))

        tasks = st.get("tasks")
        caps = st.get("capabilities")
        if not isinstance(tasks, list):
            problems.append(("SCHEMA", f"{sid}: tasks 必须为数组")); tasks = []
        if not isinstance(caps, list):
            problems.append(("SCHEMA", f"{sid}: capabilities 必须为数组")); caps = []

        # ---- J1 TASK_REF ----
        for tid in tasks:
            if tid not in task_status:
                problems.append(("TASK_REF", f"{sid}: 引用用户任务 {tid} 不在 user-task-register"))
            else:
                covered_tasks.add(tid)

        # ---- J2 CAP_REF ----
        for cid in caps:
            if cid not in cap_closed:
                problems.append(("CAP_REF", f"{sid}: 引用能力 {cid} 不在 capability-register"))
            else:
                anchored_caps.add(cid)

        # ---- J3 ACCEPTANCE ----
        acc = st.get("acceptance")
        if not isinstance(acc, dict):
            problems.append(("ACCEPTANCE", f"{sid}: acceptance 缺失或非法"))
        else:
            for k in req_acc:
                if not str(acc.get(k) or "").strip():
                    problems.append(("ACCEPTANCE", f"{sid}: acceptance.{k} 为空"))
            for tok in str(acc.get("verify_cmd") or "").split():
                tt = tok.strip("`'\"")
                if path_re.match(tt) and not file_ok(tt):
                    problems.append(("ACCEPTANCE", f"{sid}: verify_cmd 引用文件不存在：{tt}"))

        # ---- J5 STAGE_STATE ----
        if st_status == "complete":
            for tid in tasks:
                if task_status.get(tid) != "complete":
                    problems.append(("STAGE_STATE", f"{sid}: complete 但任务 {tid} 非 complete（{task_status.get(tid)}）"))
            for cid in caps:
                if cap_closed.get(cid) is False:
                    problems.append(("STAGE_STATE", f"{sid}: complete 但能力 {cid} 未 closed"))
        elif st_status in ("partial", "open"):
            if not (st.get("gap") or "").strip():
                problems.append(("STAGE_STATE", f"{sid}: {st_status} 须给出 gap 说明未走通原因"))
        elif st_status == "frozen":
            fr = (st.get("frozen_ref") or "").strip()
            if not fr:
                problems.append(("STAGE_STATE", f"{sid}: frozen 须给出 frozen_ref（planned 能力 id 或 ADR 路径）"))
            elif fr in cap_planned:
                if not cap_planned[fr]:
                    problems.append(("STAGE_STATE", f"{sid}: frozen_ref 能力 {fr} 非 {planned_field}=true"))
            elif fr.endswith(".md") and file_ok(fr):
                pass
            else:
                problems.append(("STAGE_STATE", f"{sid}: frozen_ref 无法解析（非 planned 能力 id 亦非存在的 ADR）：{fr}"))

        for dim, msg in problems:
            dims[dim].append(msg)
        per_stage.append({"journey": jid, "id": st.get("id"), "status": st_status,
                          "ok": not problems, "problems": [m for _, m in problems]})

# ---- J4 COVERAGE ----
for tid in sorted(non_frozen_task_ids):
    if tid not in covered_tasks:
        dims["COVERAGE"].append(f"非 frozen 用户任务未被任何旅程阶段覆盖：{tid}")
for cid in must_have_ids:
    if cid not in anchored_caps:
        dims["COVERAGE"].append(f"must_have 能力未被任何旅程阶段锚定：{cid}")

# ---- 度量 ----
non_frozen = [s for s in per_stage if s["status"] != "frozen"]
complete_n = [s for s in per_stage if s["status"] == "complete"]
rate = round(len(complete_n) / len(non_frozen), 4) if non_frozen else 1.0

failed = {d: v for d, v in dims.items() if v}
out_dims = [{"id": d, "ok": not v, "detail": f"问题 {len(v)} 项", "drift": v} for d, v in dims.items()]

if as_json:
    print(json.dumps({
        "gate": "USER_JOURNEY_CLOSURE",
        "status": "failed" if failed else "passed",
        "journey_stage_completion_rate": rate,
        "total_stages": len(per_stage),
        "frozen_stages": len(per_stage) - len(non_frozen),
        "complete_stages": len(complete_n),
        "covered_tasks": len(covered_tasks & non_frozen_task_ids),
        "non_frozen_tasks": len(non_frozen_task_ids),
        "must_have_total": len(must_have_ids),
        "must_have_anchored": len([c for c in must_have_ids if c in anchored_caps]),
        "dimensions": out_dims,
        "stages": per_stage,
    }, ensure_ascii=False, indent=2))
else:
    print("== 用户旅程闭环门禁（用户旅程维度补齐）==")
    print(f"  注册表：{jrel} · 阶段 {len(per_stage)} 项（frozen {len(per_stage) - len(non_frozen)}）")
    print(f"  旅程阶段完成率 journey_stage_completion_rate = {rate}（{len(complete_n)}/{len(non_frozen)}，非 frozen）")
    print(f"  用户任务覆盖 {len(covered_tasks & non_frozen_task_ids)}/{len(non_frozen_task_ids)}（非 frozen）· must_have 锚定 {len([c for c in must_have_ids if c in anchored_caps])}/{len(must_have_ids)}")
    for d in out_dims:
        print(f"  {'✓' if d['ok'] else '✗'} {d['id']:<11} {d['detail']}")
        for x in d["drift"]:
            print(f"      - {x}")
    print(f"== 结果：{'NO DRIFT' if not failed else 'DRIFT DETECTED（%d 维）' % len(failed)} ==")

sys.exit(1 if failed else 0)
PY

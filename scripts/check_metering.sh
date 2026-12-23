#!/usr/bin/env bash
# ======================================================================
# check_metering.sh — 商业化计量底座门禁（T1）
#
# 目的：把「商业化计量底座是否落地」从散文声明降维成**可判定谓词**——校验
#       T1 三件套互相匹配，漂移即 rc=1，供 CI 阻断。
#
# 口径 SSOT = .trae/governance/gates.json → metering_closure（脚本内不重复
#       硬编码路径 / 表名 / 方法名 / 端点正则）：
#         (a) Flyway 迁移存在，且含 tables 列出的表（usage_metering/tenant_plan/tenant_quota）；
#         (b) MeteringService 接口 + 实现源文件存在，且实现含 metering_methods 三方法名；
#         (c) BillingService 接口 + 实现源文件存在，且实现含 billing_methods 两方法名（[T1] 计费定价与账单结算）；
#         (d) TenantController 暴露计费端点映射（endpoint_regex）；
#         (e) 元字段自洽（治 SSOT「空壳字段」：声明了却无脚本消费）——gate_script 须指向本脚本自身且存在；
#             ci_job 须在 CI 工作流中接线；capability_id 须在能力注册表存在，且以 evidence.kind=gate
#             反挂本门禁（双向引用闭链，杜绝「声明不接线」）。
#
# 依据：docs/adr/0014-commercialization-metering-and-self-service-scope.md
#       docs/tasks/COMMERCIALIZATION_CORE_TASKS.md（T1）
#
# 用法：bash scripts/check_metering.sh
# 输出：单行机读 verdict JSON（键：predicate/value/threshold/pass/evidence/blockers）
# 退出码：0=通过；1=存在缺口；2=SSOT 读取失败
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SELF_REL="${BASH_SOURCE[0]#$ROOT/}"   # 本脚本仓库相对路径（用于 gate_script 自指校验，禁硬编码脚本名）

python3 - "$ROOT" "$SELF_REL" <<'PY'
import json, re, sys
from pathlib import Path

root = Path(sys.argv[1]); self_rel = sys.argv[2]
try:
    gates_doc = json.loads((root / ".trae/governance/gates.json").read_text(encoding="utf-8"))
    cfg = gates_doc["metering_closure"]
except Exception as e:
    print(f"[ERROR] gates.json → metering_closure 读取失败：{e}", file=sys.stderr); sys.exit(2)

mig = cfg["migration"]; tables = cfg["tables"]
iface = cfg["metering_interface"]; impl = cfg["metering_impl"]; methods = cfg["metering_methods"]
bill_iface = cfg["billing_interface"]; bill_impl = cfg["billing_impl"]; bill_methods = cfg["billing_methods"]
ctrl = cfg["endpoint_controller"]; endpoint_re = cfg["endpoint_regex"]

blockers, total, passed_checks = [], 0, 0


def read(rel):
    p = root / rel
    return p.read_text(encoding="utf-8", errors="ignore") if p.exists() else ""


def check(cond, blocker):
    global total, passed_checks
    total += 1
    if cond:
        passed_checks += 1
    else:
        blockers.append(blocker)


# ---- (a) 迁移存在 + tables 列出的表 ----
mig_txt = read(mig)
check((root / mig).exists(), f"migration_missing:{mig}")
for t in tables:
    check(re.search(rf"CREATE TABLE +IF NOT EXISTS .{re.escape(t)}.", mig_txt) is not None, f"table_missing:{t}")

# ---- (b) 计量接口 + 实现源文件存在，且实现含三方法名 ----
for f in (iface, impl):
    check((root / f).exists(), f"source_missing:{f}")
impl_txt = read(impl)
for m in methods:
    check(m in impl_txt, f"method_missing:{m}")

# ---- (c) 计费接口 + 实现源文件存在，且实现含两方法名 ----
for f in (bill_iface, bill_impl):
    check((root / f).exists(), f"billing_source_missing:{f}")
bill_txt = read(bill_impl)
for m in bill_methods:
    check(m in bill_txt, f"billing_method_missing:{m}")

# ---- (d) TenantController 暴露计费端点映射 ----
ctrl_txt = read(ctrl)
check(re.search(endpoint_re, ctrl_txt) is not None, f"billing_endpoint_missing:{ctrl}")

# ---- (e) 元字段自洽（治 SSOT 空壳字段：声明却无消费）----
# (e1) gate_script 须指向本脚本自身且文件存在
gs = cfg.get("gate_script", "")
check(gs == self_rel and (root / gs).exists(), f"gate_script_self_mismatch:{gs or '(空)'}≠{self_rel}")
# (e2) ci_job 须在 CI 工作流中接线（路径取 capability_closure.ci_file，禁硬编码）
ci_rel = (gates_doc.get("capability_closure") or {}).get("ci_file", ".github/workflows/ci-cd.yml")
ci_txt = read(ci_rel)
ci_job = cfg.get("ci_job", "")
check(bool(ci_job) and f"{ci_job}:" in ci_txt, f"ci_job_not_wired:{ci_job or '(空)'}")
# (e3) capability_id 双向引用：能力注册表须存在该 id，且以 kind=gate 反挂本门禁
reg_rel = (gates_doc.get("capability_closure") or {}).get("register", ".trae/governance/capability-register.json")
cap_id = cfg.get("capability_id", "")
cap = None
if (root / reg_rel).exists():
    try:
        reg = json.loads((root / reg_rel).read_text(encoding="utf-8"))
        cap = next((c for c in reg.get("capabilities", []) if c.get("id") == cap_id), None)
    except Exception:
        cap = None
check(cap is not None, f"capability_id_not_registered:{cap_id or '(空)'}")
if cap is not None:
    has_gate = any((e or {}).get("kind") == "gate" and (e or {}).get("ref") == gs
                   for e in (cap.get("evidence") or []))
    check(has_gate, f"capability_gate_evidence_missing:{cap_id}->{gs}")

# ---- 汇总 verdict ----
passed = len(blockers) == 0
print(json.dumps({
    "predicate": cfg.get("metric_field", "metering_base_ready"),
    "value": f"{passed_checks}/{total}",
    "threshold": str(total),
    "pass": passed,
    "evidence": [mig, iface, impl, f"{bill_iface}|{bill_impl}", ctrl],
    "blockers": blockers,
}, ensure_ascii=False))
sys.exit(0 if passed else 1)
PY

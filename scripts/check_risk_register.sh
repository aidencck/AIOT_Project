#!/usr/bin/env bash
# ======================================================================
# check_risk_register.sh — 风险库状态一致性门禁（W6，治根因 M2/M3）
#
# 目的：把「known-risks.md 状态列靠人肉维护、口径漂移无信号」降维成**可判定谓词**——
#       状态列必须落受控词表，且结构债重算值与 status_snapshot.json 采集值一致；
#       漂移即 RC=1，供 CI job `doc-code-drift-guard` 阻断。
#
# 维度（口径 SSOT = .trae/governance/gates.json 的 risk_register 段，脚本内不重复硬编码）：
#   R1 STATUS_LEXICON     每条风险/结构缺口行「状态」列命中受控状态词表（防自由文本漂移）
#   R2 STRUCT_DEBT_SYNC   重算 struct_debt == status_snapshot.json.struct_debt（状态列 ↔ 实际采集一致）
#
# 用法：bash scripts/check_risk_register.sh [--json]
# 退出码：0=一致；1=存在漂移；2=SSOT/源文件错误
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JSON=0
for a in "$@"; do
  case "$a" in
    --json) JSON=1 ;;
    *) echo "未知参数: $a（用法: bash scripts/check_risk_register.sh [--json]）" >&2; exit 2 ;;
  esac
done

python3 - "$ROOT" "$JSON" <<'PY'
import json, re, sys
from pathlib import Path

root = Path(sys.argv[1]); as_json = sys.argv[2] == "1"

try:
    gates = json.loads((root / ".trae/governance/gates.json").read_text(encoding="utf-8"))
except Exception as e:
    print(f"[ERROR] SSOT 读取失败：{e}", file=sys.stderr); sys.exit(2)

cfg = gates.get("risk_register", {})
lexicon = cfg.get("status_lexicon", [])
resolved = cfg.get("resolved_tokens", [])
risks_path = root / cfg.get("file", ".trae/knowledge/known-risks.md")
snap_path = root / cfg.get("snapshot", ".trae/status_snapshot.json")

if not lexicon:
    print("[ERROR] SSOT risk_register.status_lexicon 为空", file=sys.stderr); sys.exit(2)
if not risks_path.exists():
    print(f"[ERROR] 风险库缺失: {risks_path}", file=sys.stderr); sys.exit(2)

dims = []  # {"id","ok","detail","drift":[..]}

# ---------- 解析风险行（与 gen_status_snapshot.sh 同口径：^[RSD]\d+$ 且 >=5 列）----------
rows = []  # {"id","status"}
for line in risks_path.read_text(encoding="utf-8").splitlines():
    s = line.strip()
    if not s.startswith("|"):
        continue
    cells = [c.strip() for c in s.strip("|").split("|")]
    if len(cells) >= 5 and re.match(r"^[RSD]\d+$", cells[0]):
        rows.append({"id": cells[0], "status": cells[-1]})

if not rows:
    print("[ERROR] 未解析到任何风险行（known-risks.md 格式漂移？）", file=sys.stderr); sys.exit(2)

# ---------- R1 状态词表合规 ----------
r1 = []
for r in rows:
    st = r["status"]
    if not st or not any(t in st for t in lexicon):
        r1.append(f"{r['id']}: 状态列「{st or '(空)'}」未命中受控词表 {lexicon}")
dims.append({"id": "STATUS_LEXICON", "ok": not r1,
             "detail": f"校验 {len(rows)} 条风险行状态列", "drift": r1})

# ---------- R2 struct_debt 重算 ↔ 快照一致 ----------
struct = [r for r in rows if re.match(r"^D\d+$", r["id"])]
recomputed = sum(1 for r in struct if not any(t in r["status"] for t in resolved))
snap_debt = None
if snap_path.exists():
    try:
        snap_debt = json.loads(snap_path.read_text(encoding="utf-8")).get("struct_debt")
    except Exception:
        snap_debt = None
r2 = []
if isinstance(snap_debt, int):
    if snap_debt != recomputed:
        r2.append(f"struct_debt 快照={snap_debt} ≠ 重算={recomputed}（运行 `bash scripts/gen_status_snapshot.sh` 刷新）")
    detail = f"重算 struct_debt={recomputed} · 快照={snap_debt}"
else:
    detail = f"重算 struct_debt={recomputed} · 快照缺失/无该字段，跳过交叉校验"
dims.append({"id": "STRUCT_DEBT_SYNC", "ok": not r2, "detail": detail, "drift": r2})

failed = [d for d in dims if not d["ok"]]

if as_json:
    print(json.dumps({"gate": "RISK_REGISTER", "status": "failed" if failed else "passed",
                      "metric_field": cfg.get("metric_field", "risk_register_consistency"),
                      "dimensions": dims}, ensure_ascii=False, indent=2))
else:
    print("== 风险库状态一致性门禁（W6）==")
    for d in dims:
        print(f"  {'✓' if d['ok'] else '✗'} {d['id']:<17} {d['detail']}")
        for x in d["drift"]:
            print(f"      - {x}")
    print(f"== 结果：{'CONSISTENT' if not failed else 'DRIFT DETECTED（%d 维）' % len(failed)} ==")

sys.exit(1 if failed else 0)
PY

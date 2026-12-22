#!/usr/bin/env bash
# ======================================================================
# check_findings_triage.sh — 执行期发现台账门禁（发现 → 裁决 → 回写 反馈环）
#
# 目的：把「执行过程中发现的问题」从「散落在子 Agent 回传里、随会话丢失」升级为
#       **机器可判定的台账**——以 .trae/knowledge/known-risks.md 的 F 行为发现台账 SSOT，
#       要求每条发现都带「来源 / 严重度 / 机器锚点证据 / 明确裁决（fix|defer|wontfix）/
#       裁决依据 / 状态」，且裁决与状态自洽。漂移即 RC=1，供 CI 阻断。
#       治「Trae 编排执行期发现无人梳理 / 不判是否要解决 / 不回写」的开环
#       （子 Agent 无状态 → 中间发现无结构承载 → 门禁只卡 Agent 定义形态不卡运行期产出）。
#
# 判据（口径 SSOT = .trae/governance/gates.json 的 findings_triage 段，
#       脚本内不重复硬编码路径/词表/列名；status 词表复用 risk_register 单源）：
#   F0 SCHEMA   F 行单元格数 == columns 长度 ∧ 必备列非空 ∧ severity/decision/status 命中枚举
#   F1 DECISION fix ⟹ status 命中 resolved_tokens；defer ⟹ rationale 非空且含到期日 YYYY-MM-DD；
#               wontfix ⟹ rationale 非空
#   F2 EVIDENCE 证据非空 ∧ 含 ≥1 反引号机器锚点 ∧ 路径型 token 在仓库可达
#   F3 LEDGER   台账非空（存在 ≥1 条 F 行，或显式声明「本轮无发现」）
#
# 度量：findings_triage_coverage = 通过全部判据的 F 行数 / F 行总数（目标单调 = 1.0）
#
# 用法：bash scripts/check_findings_triage.sh [--json]
# 退出码：0=无漂移；1=存在漂移；2=SSOT/台账读取错误
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JSON=0
for a in "$@"; do
  case "$a" in
    --json) JSON=1 ;;
    *) echo "未知参数: $a（用法: bash scripts/check_findings_triage.sh [--json]）" >&2; exit 2 ;;
  esac
done

python3 - "$ROOT" "$JSON" <<'PY'
import json, re, sys
from pathlib import Path

root = Path(sys.argv[1]); as_json = sys.argv[2] == "1"

try:
    gates = json.loads((root / ".trae/governance/gates.json").read_text(encoding="utf-8"))
    cfg = gates.get("findings_triage") or {}
    rr = gates.get("risk_register") or {}
    ledger_rel = cfg.get("ledger_file", ".trae/knowledge/known-risks.md")
    text = (root / ledger_rel).read_text(encoding="utf-8")
except Exception as e:
    print(f"[ERROR] SSOT/台账读取失败：{e}", file=sys.stderr); sys.exit(2)

id_pat = re.compile(cfg.get("id_pattern", r"^F\d+$"))
columns = list(cfg.get("columns", []))
sources = set(cfg.get("sources", []))
severities = set(cfg.get("severities", []))
decisions = set(cfg.get("decisions", []))
no_finding_token = cfg.get("no_finding_token", "本轮无发现")
path_re = re.compile(cfg.get("path_token_regex", r"^[\w./*-]+\.(sh|py|java|md|json|ya?ml|xml|sql|ts|vue|js)$"))
status_lexicon = set(rr.get("status_lexicon", []))
resolved_tokens = list(rr.get("resolved_tokens", []))
date_re = re.compile(r"\d{4}-\d{2}-\d{2}")
backtick_re = re.compile(r"`([^`]+)`")

EMPTY = {"", "-", "—", "--", "n/a", "N/A"}


def is_blank(cell):
    return cell.strip() in EMPTY


def evidence_ok(ev):
    if is_blank(ev):
        return "证据为空"
    toks = backtick_re.findall(ev)
    if not toks:
        return "证据缺少机器锚点（无 `反引号` token）"
    for tk in toks:
        t = tk.strip()
        if not path_re.match(t):
            continue                      # 命令/断言片段等非路径 token 跳过
        if (root / t).exists() or list(root.glob(t)):
            continue
        return f"证据路径不可达：`{t}`"
    return ""


# ---------- 解析 F 行 ----------
rows = []
for i, line in enumerate(text.splitlines(), 1):
    s = line.strip()
    if not s.startswith("|"):
        continue
    cells = [c.strip() for c in s.strip("|").split("|")]
    if not cells or not id_pat.match(cells[0]):
        continue
    rows.append({"line": i, "id": cells[0], "cells": cells})

dims = {d: [] for d in ("SCHEMA", "DECISION", "EVIDENCE", "LEDGER")}
per_row = []

for r in rows:
    fid, cells, ln = r["id"], r["cells"], r["line"]
    problems = []

    # ---- F0 SCHEMA ----
    if len(cells) != len(columns):
        problems.append(("SCHEMA", f"{fid}: 列数 {len(cells)} ≠ 声明 {len(columns)}（{ln} 行）"))
        dims["SCHEMA"].extend(m for _, m in problems)
        per_row.append({"id": fid, "line": ln, "ok": False, "problems": [m for _, m in problems]})
        continue
    rec = dict(zip(columns, cells))
    for key in ("id", "finding", "source", "severity", "evidence", "decision", "status"):
        if is_blank(rec.get(key, "")):
            problems.append(("SCHEMA", f"{fid}: 必备列 {key} 为空"))
    if not is_blank(rec.get("source", "")) and rec["source"] not in sources:
        problems.append(("SCHEMA", f"{fid}: source 不在枚举：{rec['source']}"))
    if not is_blank(rec.get("severity", "")) and rec["severity"] not in severities:
        problems.append(("SCHEMA", f"{fid}: severity 不在枚举：{rec['severity']}"))
    if not is_blank(rec.get("decision", "")) and rec["decision"] not in decisions:
        problems.append(("SCHEMA", f"{fid}: decision 不在枚举：{rec['decision']}"))
    if not is_blank(rec.get("status", "")) and status_lexicon and not any(t in rec["status"] for t in status_lexicon):
        problems.append(("SCHEMA", f"{fid}: status 未命中受控词表：{rec['status']}"))

    # ---- F1 DECISION ----
    dec, rat, st = rec.get("decision", ""), rec.get("rationale", ""), rec.get("status", "")
    if dec == "fix":
        if not any(t in st for t in resolved_tokens):
            problems.append(("DECISION", f"{fid}: 裁决=fix 但状态未结清（{st}）"))
    elif dec == "defer":
        if is_blank(rat):
            problems.append(("DECISION", f"{fid}: 裁决=defer 必须给裁决依据"))
        elif not date_re.search(rat):
            problems.append(("DECISION", f"{fid}: 裁决=defer 的依据须含到期日 YYYY-MM-DD"))
    elif dec == "wontfix":
        if is_blank(rat):
            problems.append(("DECISION", f"{fid}: 裁决=wontfix 必须给裁决依据"))

    # ---- F2 EVIDENCE ----
    why = evidence_ok(rec.get("evidence", ""))
    if why:
        problems.append(("EVIDENCE", f"{fid}: {why}"))

    for dim, msg in problems:
        dims.setdefault(dim, []).append(msg)
    per_row.append({"id": fid, "line": ln, "decision": dec, "status": st,
                    "ok": not problems, "problems": [m for _, m in problems]})

# ---- F3 LEDGER ----
declared_empty = no_finding_token in text
if not rows and not declared_empty:
    dims["LEDGER"].append(f"台账非空：既无 F 行，也未显式声明「{no_finding_token}」")

triaged = [r for r in per_row if r["ok"]]
coverage = round(len(triaged) / len(rows), 4) if rows else 1.0
failed = {d: v for d, v in dims.items() if v}
out_dims = [{"id": d, "ok": not v, "detail": f"问题 {len(v)} 项", "drift": v} for d, v in dims.items()]

if as_json:
    print(json.dumps({
        "gate": "FINDINGS_TRIAGE",
        "status": "failed" if failed else "passed",
        "findings_triage_coverage": coverage,
        "total_findings": len(rows),
        "triaged_findings": len(triaged),
        "dimensions": out_dims,
        "rows": per_row,
    }, ensure_ascii=False, indent=2))
else:
    print("== 执行期发现台账门禁（发现 → 裁决 → 回写）==")
    print(f"  台账：{ledger_rel} · F 行 {len(rows)} 条 · 已裁决 {len(triaged)} 条")
    print(f"  发现裁决率 findings_triage_coverage = {coverage}")
    for d in out_dims:
        print(f"  {'✓' if d['ok'] else '✗'} {d['id']:<9} {d['detail']}")
        for x in d["drift"]:
            print(f"      - {x}")
    print(f"== 结果：{'NO DRIFT' if not failed else 'DRIFT DETECTED（%d 维）' % len(failed)} ==")

sys.exit(1 if failed else 0)
PY

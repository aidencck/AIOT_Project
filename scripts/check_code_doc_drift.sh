#!/usr/bin/env bash
# ======================================================================
# check_code_doc_drift.sh — 代码↔文档漂移门禁（W0.2，治根因 G2/M1）
#
# 目的：把「多事实源漂移」从人工巡检降维成**可判定谓词**——以
#       scripts/lib/services.json 为 SSOT，比对文档副本是否一致；漂移即 RC=1，
#       供 CI job `doc-code-drift-guard` 阻断（复用 service-registry-guard 模式，不另造轮子）。
#
# 维度（口径 SSOT = .trae/governance/gates.json 的 drift 段，脚本内不重复硬编码映射）：
#   D1 PORT_TABLE     端口副本一致（复用 python3 scripts/gen_topology.py --check）
#   D2 SERVICE_TABLE  architecture-map §1 服务名/端口/成熟度 = services.json
#   D3 README_STATUS  README「项目状态」列（已落地/骨架阶段）与 services.json maturity 一致
#   D4 SERVICE_RESPONSIBILITY  architecture-map §1 职责列 = services.json.responsibility（语义双层：
#                              层1 文本一致；层2 若文档显式标注 [gap:<id>] 已知偏差，则该 id 必须已登记
#                              进 gates.json.drift.responsibility_known_gaps，否则判漂移）
#   D5 RULE_MIRROR    规则副本(.cursorrules ↔ docs/*.md)锚点同现：.cursorrules 为规则 SSOT，
#                     docs/*.md 副本须完整重述红线锚点（缺任一 token 即判漂移）
#
# 用法：bash scripts/check_code_doc_drift.sh [--json]
# 退出码：0=无漂移；1=存在漂移；2=SSOT/参数错误
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JSON=0
for a in "$@"; do
  case "$a" in
    --json) JSON=1 ;;
    *) echo "未知参数: $a（用法: bash scripts/check_code_doc_drift.sh [--json]）" >&2; exit 2 ;;
  esac
done

python3 - "$ROOT" "$JSON" <<'PY'
import json, re, subprocess, sys
from pathlib import Path

root = Path(sys.argv[1]); as_json = sys.argv[2] == "1"

try:
    ssot = json.loads((root / "scripts/lib/services.json").read_text(encoding="utf-8"))
    gates = json.loads((root / ".trae/governance/gates.json").read_text(encoding="utf-8"))
except Exception as e:
    print(f"[ERROR] SSOT 读取失败：{e}", file=sys.stderr); sys.exit(2)

svcs = ssot["services"]
drift = gates.get("drift", {})
tokens = drift.get("maturity_tokens", {})
am_cfg = drift.get("architecture_map", {})
rm_cfg = drift.get("readme", {})

dims = []  # {"id","ok","detail","drift":[..]}


def section(text, marker):
    out, on = [], False
    for ln in text.splitlines():
        if ln.startswith(marker):
            on = True; continue
        if on and ln.startswith("## "):
            break
        if on:
            out.append(ln)
    return out


# ---------- D1 端口副本（复用既有生成器，不另造轮子）----------
rc = subprocess.run(["python3", "scripts/gen_topology.py", "--check"],
                    cwd=str(root), capture_output=True, text=True).returncode
dims.append({
    "id": "PORT_TABLE", "ok": rc == 0,
    "detail": f"gen_topology.py --check rc={rc}",
    "drift": [] if rc == 0 else ["端口副本与 SSOT 不一致 → 运行 `python3 scripts/gen_topology.py` 修正"],
})

# ---------- D2 architecture-map §1 服务表（端口 + 成熟度）----------
am_path = root / am_cfg.get("file", ".trae/knowledge/architecture-map.md")
am_rows = {}
if am_path.exists():
    for ln in section(am_path.read_text(encoding="utf-8"), am_cfg.get("section_marker", "## 1.")):
        if not ln.strip().startswith("|"):
            continue
        cells = [c.strip() for c in ln.strip().strip("|").split("|")]
        if len(cells) < 4 or cells[0] == "服务" or set(cells[0]) <= set("-: "):
            continue
        am_rows[cells[0]] = cells
d2 = []
for s in svcs:
    name, port, mat = s["name"], str(s["port"]), s.get("maturity")
    row = am_rows.get(name)
    if row is None:
        d2.append(f"{name}: architecture-map §1 缺该服务行")
        continue
    if row[1] != port:
        d2.append(f"{name}: 端口 architecture-map={row[1]} ≠ SSOT={port}")
    exp = tokens.get(mat, {}).get("architecture-map")
    if exp and row[-1] != exp:
        d2.append(f"{name}: 成熟度 architecture-map={row[-1]} ≠ SSOT({mat})={exp}")
dims.append({"id": "SERVICE_TABLE", "ok": not d2,
             "detail": f"比对 {len(svcs)} 服务（端口 + 成熟度列）", "drift": d2})

# ---------- D3 README 状态列 ----------
rm_path = root / rm_cfg.get("file", "README.md")
groups = {}
if rm_path.exists():
    for ln in section(rm_path.read_text(encoding="utf-8"), rm_cfg.get("section_marker", "## 项目状态")):
        m = re.match(r"-\s*([^：:]+)[：:](.*)", ln.strip())
        if not m:
            continue
        label, body = m.group(1).strip(), m.group(2)
        groups[label] = set(re.findall(r"`([^`]+)`", body))
d3 = []
for s in svcs:
    name, mat = s["name"], s.get("maturity")
    exp = tokens.get(mat, {}).get("readme")
    actual = [lbl for lbl, ns in groups.items() if name in ns]
    if exp and exp not in actual:
        d3.append(f"{name}: README 分组={actual or '未出现'} ≠ SSOT({mat})={exp}")
dims.append({"id": "README_STATUS", "ok": not d3,
             "detail": f"README 分组={sorted(groups)}", "drift": d3})

# ---------- D4 architecture-map §1 职责列（service_responsibility，F2 语义双层）----------
rfield = drift.get("responsibility_field", "responsibility")
gap_marker = drift.get("gap_marker", "[gap:")
gap_rx = re.escape(gap_marker) + r"([^\]\s]+)\]"
known_gaps = {}
for g in drift.get("responsibility_known_gaps", []):
    known_gaps.setdefault(g["service"], {})[g["id"]] = g.get("note", "")
d4, d4_notes = [], []
for s in svcs:
    name = s["name"]
    exp = s.get(rfield)
    row = am_rows.get(name)
    if row is None:
        continue  # 缺行由 D2 报告，避免重复
    if not exp:
        d4.append(f"{name}: SSOT 缺 {rfield} 字段")
        continue
    raw = row[2] if len(row) > 2 else ""
    gids = re.findall(gap_rx, raw)
    text = re.sub(re.escape(gap_marker) + r"[^\]]*\]", "", raw).strip()  # 剥除标注后的纯文本
    reg = known_gaps.get(name, {})
    # 层1：文本一致（含标注剥离后相等）
    if text != exp:
        d4.append(f"{name}: 职责 architecture-map={text or '(空)'} ≠ SSOT={exp}")
        continue
    # 层2：显式标注的已知偏差必须已登记，否则视为「用未登记标注掩盖漂移」
    unresolved = [g for g in gids if g not in reg]
    if unresolved:
        d4.append(f"{name}: 职责列标注未登记 gap {unresolved}（须登记进 gates.json.drift.responsibility_known_gaps）")
        continue
    if gids:
        d4_notes.append(f"{name}: 已登记已知偏差 {gids}（文本=SSOT={exp}，语义待 W1 边界裁决）")
dims.append({"id": "SERVICE_RESPONSIBILITY", "ok": not d4,
             "detail": f"比对 {len(svcs)} 服务职责列（语义双层：文本 + 已登记已知偏差 {len(d4_notes)} 处）",
             "drift": d4, "notes": d4_notes})

# ---------- D5 规则副本漂移（rule_mirror，F5：.cursorrules ↔ docs/*.md）----------
mirror = drift.get("rule_mirror", {})
ssot_rel = mirror.get("ssot", ".cursorrules")
anchors = mirror.get("anchors", [])
d5, d5_notes = [], []
ssot_path = root / ssot_rel
if not ssot_path.exists():
    d5.append(f"规则 SSOT {ssot_rel} 不存在")
else:
    ssot_text = ssot_path.read_text(encoding="utf-8")
    for anchor in anchors:
        aid = anchor.get("id", "?")
        # 层1：SSOT 自身须仍陈述该锚点（防『改 SSOT 不改副本』反向漏检）
        miss_ssot = [t for t in anchor.get("ssot_require", []) if t not in ssot_text]
        if miss_ssot:
            d5.append(f"{aid}: SSOT {ssot_rel} 缺锚点同现 {miss_ssot}")
            continue
        # 层2：每份副本须完整重述该锚点（缺任一 token 即判漂移）
        for rel, need in anchor.get("mirrors", {}).items():
            mp = root / rel
            if not mp.exists():
                d5.append(f"{aid}: 副本 {rel} 不存在")
                continue
            mt = mp.read_text(encoding="utf-8")
            miss = [t for t in need if t not in mt]
            if miss:
                d5.append(f"{aid}: 副本 {rel} 缺锚点同现 {miss}（{ssot_rel} 已声明，副本需同步重述）")
n_mirrors = sum(len(a.get("mirrors", {})) for a in anchors)
d5_notes.append(f"比对 {len(anchors)} 锚点 / {n_mirrors} 副本（SSOT={ssot_rel}，判据=锚点同现）")
dims.append({"id": "RULE_MIRROR", "ok": not d5,
             "detail": "; ".join(d5_notes), "drift": d5})

failed = [d for d in dims if not d["ok"]]

if as_json:
    print(json.dumps({"gate": "DOC_CODE_DRIFT",
                      "status": "failed" if failed else "passed",
                      "dimensions": dims}, ensure_ascii=False, indent=2))
else:
    print("== 代码↔文档漂移门禁（W0.2）==")
    for d in dims:
        print(f"  {'✓' if d['ok'] else '✗'} {d['id']:<14} {d['detail']}")
        for x in d["drift"]:
            print(f"      - {x}")
        for x in d.get("notes", []):
            print(f"      ~ {x}")
    print(f"== 结果：{'NO DRIFT' if not failed else 'DRIFT DETECTED（%d 维）' % len(failed)} ==")

sys.exit(1 if failed else 0)
PY

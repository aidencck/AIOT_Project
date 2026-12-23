#!/usr/bin/env bash
#
# check_gate_first.sh — 门禁先行门禁（GATE_FIRST）
#
# 目的：把 §5.4①「门禁先行规则」从纸质纪律升级为**可机械触发**的门禁——
#       任何对「托管事实」的治理类变更，必须携带「可判定谓词 + 门禁脚本指针 + 度量字段」三件套，
#       否则阻断合并（治根因 M2 门禁单维/缺度量、M4 文档先行而非门禁先行）。
#
# 治理类 glob / 声明块语法 / 机器形态口径来自 SSOT：.trae/governance/gates.json → gate_first
# 纪律正文见：.trae/checklists/GATE_FIRST.md
#
# 用法：bash scripts/check_gate_first.sh [--base <git-ref>] [--json]
#   --base <ref>  对比基线（默认：GITHUB_BASE_REF → origin/main）
#   --json        输出机器可读 JSON（含 gate_first_coverage 度量字段）
# 退出码：0=通过/非治理类（跳过）；1=治理类变更缺三件套；2=参数错误
#
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BASE=""; JSON=0
while [ $# -gt 0 ]; do
  case "$1" in
    --base) BASE="$2"; shift 2 ;;
    --json) JSON=1; shift ;;
    *) echo "未知参数: $1（用法: bash scripts/check_gate_first.sh [--base <ref>] [--json]）" >&2; exit 2 ;;
  esac
done

python3 - "$ROOT" "$BASE" "$JSON" <<'PY'
import json, os, re, subprocess, sys
from datetime import date
from pathlib import Path

root = Path(sys.argv[1]); base_arg = sys.argv[2]; json_out = sys.argv[3] == "1"

sys.path.insert(0, str(root / "scripts" / "lib"))
import vibe_ssot  # noqa: E402

ssot = vibe_ssot.load(root)
gf = ssot["gate_first"]
gov_globs = gf["governance_globs"]
decl_globs = gf["declaration_globs"]
machine_form = gf.get("machine_form", "")
marker = gf["marker"]
today = date.today()

# 存量豁免表（先于规则引入的治理资产）：review-by 到期即失效，重新计入违规
_gfmap = {}
for g in gf.get("grandfathered", []):
    p, rb = g.get("path", ""), g.get("review-by", "")
    try:
        valid = date.fromisoformat(rb) >= today
    except (ValueError, TypeError):
        valid = False
    _gfmap[p] = {"entry": g, "valid": valid}

BLOCK = re.compile(r"<!--\s*" + re.escape(marker) + r"(?P<body>.*?)-->", re.S)
OP = re.compile(r"[=<>≥≤]|!=|单调(上升|下降)")
METRIC = re.compile(r"^[a-z][a-z0-9_]{2,}$")


def git(*args):
    r = subprocess.run(["git", "-C", str(root)] + list(args), capture_output=True, text=True)
    # 仅去尾部换行：`git status --porcelain` 首行的前导空格是状态列语义，整串 strip 会吞掉首行路径首字符（漏检首个治理文件）
    return r.returncode, r.stdout.rstrip("\n")


def match_globs(path, globs):
    return any(vibe_ssot._glob_to_re(g).match(path) for g in globs)


def field(body, label):
    m = re.search(rf"{label}\s*[:：]\s*(.+)", body)
    return m.group(1).strip() if m else ""


def block_valid(body):
    """校验三件套：①预词含算符 ②门禁脚本存在 ③度量字段合法。"""
    pred = field(body, "谓词")
    script = field(body, "门禁脚本").strip("`").strip()
    metric = field(body, "度量字段").strip("`").strip()
    if not pred or not OP.search(pred):
        return False, "①谓词缺失或无可判定算符"
    if not script or not (root / script).exists():
        return False, f"②门禁脚本指针无效/不存在: {script or '(空)'}"
    if not METRIC.match(metric):
        return False, f"③度量字段非法: {metric or '(空)'}"
    return True, "三件套齐备"


# ---------- 解析基线 ----------
base = base_arg or os.environ.get("GITHUB_BASE_REF", "")
if base and git("rev-parse", "--verify", "-q", base)[0] != 0:
    if git("rev-parse", "--verify", "-q", f"origin/{base}")[0] == 0:
        base = f"origin/{base}"
base_ok = bool(base) and git("rev-parse", "--verify", "-q", base)[0] == 0
if not base_ok:
    base = ""

# ---------- 采集变更集（含状态 A/M）----------
status = {}
if base_ok:
    _, out = git("diff", "--name-status", f"{base}...HEAD")
    for line in out.splitlines():
        parts = line.split("\t")
        if len(parts) >= 2:
            status.setdefault(parts[-1], set()).add(parts[0][:1])
_, out = git("status", "--porcelain")
for line in out.splitlines():
    if len(line) < 4:
        continue
    code, path = line[:2], line[3:].strip()
    if "->" in path:
        path = path.split("->")[-1].strip()
    pset = status.setdefault(path, set())
    if code.strip() == "??":
        pset.add("A")
    else:
        for c in code:
            if c in "AMDR":
                pset.add(c)

gov = sorted(p for p in status if match_globs(p, gov_globs))

if not gov:
    print("== 门禁先行门禁（GATE_FIRST）==")
    print(f"  base={base or '(工作区)'} · 治理类变更 0 个 → 跳过（非治理类变更）")
    print("== 结果：GATE_FIRST SKIP ==")
    sys.exit(0)

violations = []
required = []
grandfathered_hits = []
compliant = 0
for p in gov:
    codes = status[p]
    if p == machine_form:
        compliant += 1  # 机器形态：governance_dimensions 记录即三件套
        continue
    g = _gfmap.get(p)
    if g and g["valid"]:
        grandfathered_hits.append(p)  # 存量豁免（review-by 未到期）：计入合规
        compliant += 1
        continue
    is_doc = match_globs(p, decl_globs)
    if "A" in codes and is_doc:
        required.append(p)
        txt = (root / p).read_text(encoding="utf-8", errors="ignore") if (root / p).exists() else ""
        m = BLOCK.search(txt)
        if not m:
            violations.append((p, "新增治理资产缺少 GATE-FIRST 声明块"))
        else:
            ok, why = block_valid(m.group("body"))
            if ok:
                compliant += 1
            else:
                violations.append((p, why))
    elif "M" in codes and is_doc and (root / p).exists():
        new_txt = (root / p).read_text(encoding="utf-8", errors="ignore")
        _, old_txt = git("show", f"HEAD:{p}")
        if marker in old_txt and marker not in new_txt:
            violations.append((p, "移除了既有 GATE-FIRST 声明块"))
        else:
            compliant += 1
    else:
        # 新增脚本（即「②门禁脚本指针」本体）等其它治理类 → 视为合规
        compliant += 1

coverage = round(compliant / len(gov), 4) if gov else 1.0

if json_out:
    print(json.dumps({
        "gate": "GATE_FIRST", "status": "failed" if violations else "passed",
        "base": base or "(working-tree)",
        "governance_changed": gov,
        "required_declaration": required,
        "grandfathered": grandfathered_hits,
        "violations": [{"file": f, "reason": r} for f, r in violations],
        "gate_first_coverage": coverage,
    }, ensure_ascii=False, indent=2))
    sys.exit(1 if violations else 0)

print("== 门禁先行门禁（GATE_FIRST）==")
print(f"  base={base or '(工作区)'} · 治理类变更 {len(gov)} 个 · 需声明块 {len(required)} 个")
for p in gov:
    print(f"    · 治理类: {p}")
if grandfathered_hits:
    print(f"  ↷ 存量豁免（review-by 未到期，计入合规）{len(grandfathered_hits)} 个：")
    for p in grandfathered_hits:
        print(f"      - {p}（review-by {_gfmap[p]['entry'].get('review-by')}）")
if violations:
    print("  ✗ 治理类变更缺「谓词+门禁脚本+度量字段」三件套：")
    for f, r in violations:
        print(f"      - {f}: {r}")
    print("    修复：按 .trae/checklists/GATE_FIRST.md §3 在文件内加入 GATE-FIRST 声明块，")
    print("          或在 .trae/governance/gates.json → governance_dimensions 增一条机械化维度。")
    print("== 结果：GATE_FIRST FAIL ==")
    sys.exit(1)
print(f"  ✓ 三件套齐备 · gate_first_coverage={coverage}")
print("== 结果：GATE_FIRST PASS ==")
sys.exit(0)
PY

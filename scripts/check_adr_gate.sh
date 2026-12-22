#!/usr/bin/env bash
#
# check_adr_gate.sh — 架构决策留痕门禁（ADR_REQUIRED）
#
# 目的：把 W0.3「ADR 机制」从纸质约定升级为**可机械触发**的门禁——
#       当变更触及「边界类」文件（鉴权 / 越权 / 幂等 / 迁移 / 跨服务契约）时，
#       必须存在对应的 ADR（docs/adr/NNNN-*.md）引用本次变更，否则阻断（治根因 G3 边界决策无留痕）。
#
# 边界类判定与 ADR 目录口径来自 SSOT：.trae/governance/gates.json → spec_review + adr
#
# 用法：bash scripts/check_adr_gate.sh [--base <git-ref>] [--json]
#   --base <ref>  对比基线（默认：GITHUB_BASE_REF → origin/main → HEAD~1）
#   --json        输出机器可读 JSON
# 退出码：0=通过/非边界类（跳过）；1=边界类变更缺 ADR；2=参数错误
#
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BASE=""; JSON=0
while [ $# -gt 0 ]; do
  case "$1" in
    --base) BASE="$2"; shift 2 ;;
    --json) JSON=1; shift ;;
    *) echo "未知参数: $1（用法: bash scripts/check_adr_gate.sh [--base <ref>] [--json]）" >&2; exit 2 ;;
  esac
done

python3 - "$ROOT" "$BASE" "$JSON" <<'PY'
import json, os, subprocess, sys
from pathlib import Path

root = Path(sys.argv[1]); base_arg = sys.argv[2]; json_out = sys.argv[3] == "1"

sys.path.insert(0, str(root / "scripts" / "lib"))
import vibe_ssot  # noqa: E402

ssot = vibe_ssot.load(root)
adr_cfg = ssot["adr"]


def git(*args):
    r = subprocess.run(["git", "-C", str(root)] + list(args), capture_output=True, text=True)
    return r.returncode, r.stdout.strip()


def resolvable(ref):
    return bool(ref) and git("rev-parse", "--verify", "-q", ref)[0] == 0


def is_ancestor(a, b):
    """a 是否为 b 的祖先（a 更旧）。"""
    return git("merge-base", "--is-ancestor", a, b)[0] == 0


# --- 基线（对比基）---
base = base_arg or os.environ.get("GITHUB_BASE_REF", "")
if base and not resolvable(base) and resolvable(f"origin/{base}"):
    base = f"origin/{base}"
if not resolvable(base):
    base = "origin/main" if resolvable("origin/main") else "HEAD~1"

# --- ADR 规则生效下界（enforce_from）：仅校验规则引入之后的变更，存量历史不计（避免回溯追责）---
ef = ssot["spec_review"].get("enforce_from", "")
if not resolvable(ef):
    _, sha = git("log", "--diff-filter=A", "-1", "--format=%H", "--",
                 "scripts/check_spec_review_gate.sh", "scripts/check_adr_gate.sh")
    ef = sha or "HEAD"

# 实际下界取「更新」的一方：ef 是 base 的后代则用 ef，否则用 base
if resolvable(ef) and not resolvable(base):
    lower = ef
elif resolvable(base) and resolvable(ef) and is_ancestor(base, ef):
    lower = ef
else:
    lower = base

changed = []
if resolvable(lower):
    _, out = git("diff", "--name-only", f"{lower}...HEAD")
    changed = [l for l in out.splitlines() if l.strip()]
# 工作区（未提交）变更始终纳入，保证本地自检覆盖「即将提交」的内容
for args in (["diff", "--name-only", "HEAD"], ["diff", "--name-only", "--cached"]):
    _, out = git(*args)
    changed += [l for l in out.splitlines() if l.strip()]
_, out = git("ls-files", "--others", "--exclude-standard")
changed += [l for l in out.splitlines() if l.strip()]
changed = sorted(set(changed))

boundary = vibe_ssot.classify_boundary(changed, ssot)

if not boundary:
    print("== 架构决策留痕门禁（ADR_REQUIRED）==")
    print(f"  下界={lower}（enforce_from={ef}） · 变更文件 {len(changed)} 个 · 边界类 0 个 → 跳过（非边界类变更）")
    print("== 结果：ADR SKIP ==")
    sys.exit(0)

adr_dir = root / adr_cfg["dir"]
template = adr_cfg.get("template", "")
head_sha = git("rev-parse", "--short", "HEAD")[1] if git("rev-parse", "--short", "HEAD")[0] == 0 else ""
adrs = []
if adr_dir.exists():
    adrs = [f for f in sorted(adr_dir.glob(adr_cfg["pattern"])) if f.name != template]

covered = False
evidence = ""
for adr in adrs:
    txt = adr.read_text(encoding="utf-8", errors="ignore")
    if head_sha and head_sha in txt:
        covered, evidence = True, f"{adr.relative_to(root)} 引用 HEAD {head_sha}"
        break
    hit = next((f for f in boundary if f in txt), None)
    if hit:
        covered, evidence = True, f"{adr.relative_to(root)} 覆盖 {hit}"
        break

if json_out:
    print(json.dumps({
        "gate": "ADR_REQUIRED", "status": "passed" if covered else "failed",
        "base": base, "lower_bound": lower, "enforce_from": ef,
        "boundary_changed": boundary, "adr_files": [str(a.relative_to(root)) for a in adrs],
        "evidence": evidence,
    }, ensure_ascii=False, indent=2))
    sys.exit(0 if covered else 1)

print("== 架构决策留痕门禁（ADR_REQUIRED）==")
print(f"  下界={lower}（enforce_from={ef}） · 变更文件 {len(changed)} 个 · 边界类 {len(boundary)} 个")
for f in boundary:
    print(f"    · 边界类: {f}")
print(f"  ADR 目录: {adr_cfg['dir']}（pattern={adr_cfg['pattern']}）· 已有 ADR {len(adrs)} 份")
if covered:
    print(f"  ✓ 覆盖证据: {evidence}")
    print("== 结果：ADR PASS ==")
    sys.exit(0)
print("  ✗ 边界类变更缺少 ADR → 先产出 ADR 再提交")
print(f"    修复：复制 {adr_cfg['dir']}/{template} 为 {adr_cfg['dir']}/NNNN-<slug>.md，")
print(f"          内容引用 HEAD {head_sha} 或上述任一边界文件路径。")
print("== 结果：ADR FAIL ==")
sys.exit(1)
PY

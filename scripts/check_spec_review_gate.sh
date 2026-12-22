#!/usr/bin/env bash
#
# check_spec_review_gate.sh — 独立验证门禁（SPEC_REVIEW_COVER）
#
# 目的：把 OP-5「独立验证 Agent（spec-reviewer）」从「纸质约定」升级为**可机械触发**的门禁——
#       当变更触及「边界类」文件（鉴权 / 越权 / 幂等 / 迁移 / 跨服务契约）时，
#       必须存在对应的 AC 对齐报告（spec-reviewer 产物），否则阻断。
#
# 边界类判定与报告路径来自 SSOT：.trae/governance/gates.json → spec_review
#
# 用法：bash scripts/check_spec_review_gate.sh [--base <git-ref>] [--report-dir <dir>]
#   --base <ref>       对比基线（默认：GITHUB_BASE_REF → origin/main → HEAD~1）
#   --report-dir <dir> 报告目录（默认取 SSOT report_dir）
# 环境变量：SPEC_REVIEW_REPORT=path  直接指定报告文件（优先）
# 退出码：0=通过/非边界类（跳过）；1=边界类变更缺报告；2=参数错误
#
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BASE=""
REPORT_DIR=""
while [ $# -gt 0 ]; do
  case "$1" in
    --base)       BASE="$2"; shift 2 ;;
    --report-dir) REPORT_DIR="$2"; shift 2 ;;
    *) echo "未知参数: $1" >&2; exit 2 ;;
  esac
done

python3 - "$ROOT" "$BASE" "$REPORT_DIR" <<'PY'
import os, subprocess, sys
from pathlib import Path

root = Path(sys.argv[1])
base_arg = sys.argv[2]
report_dir_arg = sys.argv[3]

sys.path.insert(0, str(root / "scripts" / "lib"))
import vibe_ssot  # noqa: E402

ssot = vibe_ssot.load(root)
sr = ssot["spec_review"]
report_dir = Path(report_dir_arg) if report_dir_arg else (root / sr["report_dir"])


def git(*args):
    r = subprocess.run(["git", "-C", str(root)] + list(args), capture_output=True, text=True)
    return r.returncode, r.stdout.strip()


def resolvable(ref):
    return bool(ref) and git("rev-parse", "--verify", "-q", ref)[0] == 0


def is_ancestor(a, b):
    """a 是否为 b 的祖先（a 更旧）。"""
    return git("merge-base", "--is-ancestor", a, b)[0] == 0


# ---------- 解析 base ----------
base = base_arg or os.environ.get("GITHUB_BASE_REF", "")
if base and not resolvable(base) and resolvable(f"origin/{base}"):
    # GITHUB_BASE_REF 是分支名，尝试 origin/<name>
    base = f"origin/{base}"
if not resolvable(base):
    base = "origin/main" if resolvable("origin/main") else "HEAD~1"

# ---------- 规则生效下界（enforce_from）：仅校验规则引入之后的变更，存量历史不计（避免回溯追责）----------
ef = sr.get("enforce_from", "")
if not resolvable(ef):
    _, sha = git("log", "--diff-filter=A", "-1", "--format=%H", "--",
                 "scripts/check_spec_review_gate.sh", "scripts/check_adr_gate.sh")
    ef = sha or "HEAD"

if resolvable(ef) and not resolvable(base):
    lower = ef
elif resolvable(base) and resolvable(ef) and is_ancestor(base, ef):
    lower = ef
else:
    lower = base

# ---------- 采集变更文件 ----------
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
    print("== 独立验证门禁（SPEC_REVIEW_COVER）==")
    print(f"  下界={lower}（enforce_from={ef}） · 变更文件 {len(changed)} 个 · 边界类 0 个 → 跳过（非边界类变更）")
    print("== 结果：SPEC_REVIEW SKIP ==")
    sys.exit(0)

# ---------- 边界类变更 → 必须有 AC 对齐报告 ----------
_, head_sha = git("rev-parse", "--short", "HEAD")
reports = []
env_report = os.environ.get("SPEC_REVIEW_REPORT", "")
if env_report and Path(env_report).exists():
    reports.append(Path(env_report))
elif report_dir.exists():
    reports += sorted(report_dir.glob(sr["report_pattern"]))

covered = False
cover_evidence = ""
targets = [f for f in boundary]
for rp in reports:
    txt = rp.read_text(encoding="utf-8", errors="ignore")
    if head_sha and head_sha in txt:
        covered, cover_evidence = True, f"{rp} 引用 HEAD {head_sha}"
        break
    hit = next((f for f in targets if f in txt), None)
    if hit:
        covered, cover_evidence = True, f"{rp} 覆盖 {hit}"
        break

print("== 独立验证门禁（SPEC_REVIEW_COVER）==")
print(f"  下界={lower}（enforce_from={ef}） · 变更文件 {len(changed)} 个 · 边界类 {len(boundary)} 个")
for f in boundary:
    print(f"    · 边界类: {f}")
print(f"  报告目录: {report_dir}（pattern={sr['report_pattern']}）· 命中报告 {len(reports)} 个")
if covered:
    print(f"  ✓ 覆盖证据: {cover_evidence}")
    print("== 结果：SPEC_REVIEW PASS ==")
    sys.exit(0)

print("  ✗ 边界类变更缺少 AC 对齐报告 → 触发 spec-reviewer 产出报告后再提交")
print("    修复：调用 .trae/agents/spec-reviewer.md 对照 docs/sprints/* 的 AC 审 diff，")
print(f"          将报告写入 {report_dir}/spec-review-<sha>.md（内容含 HEAD {head_sha} 或上述任一边界文件路径）")
print("== 结果：SPEC_REVIEW FAIL ==")
sys.exit(1)
PY

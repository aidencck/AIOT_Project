#!/usr/bin/env bash
#
# check_vibe_gates.sh — AI Vibe 治理确定性门禁（把「散文规则」升级为「确定性强制」）
#
# 聚合四类硬门禁，任一 FAIL 即退出码 1（供 pre-commit / CI 阻断）：
#   ROOT_RULE_GATE   AGENTS.md ≤200 行 + 首 10 行含 3 条命令 + .cursorrules 指针 + 红线 5 域一致（OP-1）
#   SNAPSHOT_FRESH   快照结构性合法（+ 可重生成）；--require-fresh 时额外断言 age ≤ 24h（OP-3）
#   FUZZY_GATE_ZERO  门禁区阈值级模糊词命中 = 0（豁免区须「理由+复审日期」且未过期）（OP-4）
#   BASELINE         .trae 四子系统基线巡检退出码 = 0（复用 check_trae_baseline.sh）
#
# 阈值/词表/扫描范围全部来自 SSOT：.trae/governance/gates.json（口径漂移度=0）
#
# 用法：bash scripts/check_vibe_gates.sh [--ci] [--require-fresh] [--refresh] [--skip-snapshot] [--skip-baseline] [--json]
#   --ci               CI 模式：快照只校验「结构性合法 + 可重生成」，**不卡 age**
#                      （CI 无「日更提交」动作，卡 age 会导致无提交即永久红）
#   --require-fresh    强制断言快照新鲜度 age ≤ 24h（编排 L0 入口 / 日更作业使用）
#   --refresh          先运行 gen_status_snapshot.sh 刷新快照，再断言
#   --skip-snapshot    跳过快照断言（pre-commit 用：新鲜度属 CI/日更/运行时职责）
#   --skip-baseline    跳过四子系统基线（CI 已有独立 step，避免重复执行）
#   --json             输出机器可读 JSON（供编排 Agent / 复盘统计消费）；此时人读文本走 stderr
# 退出码：0=全部通过；1=存在 FAIL；2=参数错误
#
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

CI_MODE=0; REFRESH=0; REQUIRE_FRESH=0; SKIP_SNAPSHOT=0; SKIP_BASELINE=0; JSON=0
for _a in "$@"; do
  case "$_a" in
    --ci)             CI_MODE=1 ;;
    --require-fresh)  REQUIRE_FRESH=1 ;;
    --refresh)        REFRESH=1 ;;
    --skip-snapshot)  SKIP_SNAPSHOT=1 ;;
    --skip-baseline)  SKIP_BASELINE=1 ;;
    --json)           JSON=1 ;;
    *) echo "未知参数: $_a" >&2; exit 2 ;;
  esac
done

if [ "$REFRESH" -eq 1 ]; then
  echo "[refresh] 刷新 L0 感知快照 ..." >&2
  bash "$ROOT/scripts/gen_status_snapshot.sh" >&2 || echo "[refresh] 快照刷新失败，继续按现状断言" >&2
fi

python3 - "$ROOT" "$CI_MODE" "$REQUIRE_FRESH" "$SKIP_SNAPSHOT" "$SKIP_BASELINE" "$JSON" <<'PY'
import json, subprocess, sys
from datetime import datetime, timezone
from pathlib import Path

sys.path.insert(0, str(Path(sys.argv[1]) / "scripts" / "lib"))
import vibe_ssot  # noqa: E402

root = Path(sys.argv[1])
ci_mode = sys.argv[2] == "1"
require_fresh = sys.argv[3] == "1"
skip_snap = sys.argv[4] == "1"
skip_base = sys.argv[5] == "1"
json_out = sys.argv[6] == "1"

ssot = vibe_ssot.load(root)
results = []
metrics = {}


def rec(gate, ok, detail):
    results.append({"gate": gate, "ok": bool(ok), "detail": detail})


# ---------- BASELINE（复用现成脚本，保持单一事实源）----------
if skip_base:
    rec("BASELINE", True, "跳过（--skip-baseline）")
else:
    cmd = ["bash", "scripts/check_trae_baseline.sh"] + (["--ci"] if ci_mode else [])
    rc = subprocess.run(cmd, cwd=str(root), capture_output=True, text=True).returncode
    rec("BASELINE", rc == 0, "四子系统基线通过" if rc == 0 else f"未通过 rc={rc}（详见 bash scripts/check_trae_baseline.sh）")

# ---------- ROOT_RULE_GATE（OP-1）----------
rr = ssot["root_rule"]
agents = root / rr["file"]
if not agents.exists():
    rec("ROOT_RULE_GATE", False, f"{rr['file']} 缺失于仓库根")
else:
    txt = agents.read_text(encoding="utf-8")
    lines = txt.splitlines()
    n = len(lines)
    metrics["root_rule_lines"] = n
    head = "\n".join(lines[: rr["head_lines"]])
    cmds = all(c in head for c in rr["required_commands"])
    rl = rr["redline"]
    ptr = rl["pointer"] in txt
    cr = root / rl["pointer"]
    ptr_file_ok = cr.exists()
    ptr_marker_ok = ptr_file_ok and rl["cursorrules_marker"] in cr.read_text(encoding="utf-8", errors="ignore")
    agents_marker_ok = rl["agents_marker"] in txt
    # 双向 5 域一致：domains_scope 内**每个**文件都必须含全部域词（SSOT：gates.json → root_rule.redline.domains_scope）
    scope = rl.get("domains_scope") or [rr["file"]]
    scope_missing = {}
    for sp in scope:
        if sp == rr["file"]:
            stxt = txt
        else:
            spf = root / sp
            stxt = spf.read_text(encoding="utf-8", errors="ignore") if spf.exists() else ""
        miss = [d for d in rl["domains"] if d not in stxt]
        if miss:
            scope_missing[sp] = miss
    domains_ok = not scope_missing
    redline_ok = ptr and ptr_file_ok and ptr_marker_ok and agents_marker_ok and domains_ok
    ok = (n <= rr["max_lines"]) and cmds and redline_ok
    detail = (f"lines={n}(需≤{rr['max_lines']}) · head_cmds={cmds} · ptr={rl['pointer']} · "
              f"红线5域(scope={len(scope)}文件双向)={domains_ok} · agents_marker={agents_marker_ok} · "
              f"cursorrules_marker={ptr_marker_ok}")
    if scope_missing:
        detail += f" · 缺域={scope_missing}"
    rec("ROOT_RULE_GATE", ok, detail)

# ---------- SNAPSHOT（OP-3）----------
sn = ssot["snapshot"]
snap = root / sn["file"]
if skip_snap:
    rec("SNAPSHOT_FRESH", True, "跳过（--skip-snapshot：新鲜度属 CI/日更/运行时职责）")
else:
    problems = []
    keys_ok = False
    age_h = None
    if not snap.exists():
        problems.append(f"{sn['file']} 缺失 → 运行 bash scripts/gen_status_snapshot.sh")
    else:
        try:
            d = json.loads(snap.read_text(encoding="utf-8"))
            missing = [k for k in sn["required_keys"] if k not in d]
            keys_ok = not missing
            if missing:
                problems.append(f"缺字段 {missing}")
            gen = datetime.fromisoformat(d["generated_at"])
            age_h = (datetime.now(timezone.utc) - gen).total_seconds() / 3600.0
        except Exception as e:
            problems.append(f"快照非法：{e}")
    if age_h is not None:
        metrics["snapshot_age_h"] = round(age_h, 2)

    # 可重生成校验：CI 下证明快照可由 SSOT 源重生成（CI 不卡 age 的替代不变式）
    regenerable = None
    if ci_mode:
        tmp = root / ".trae" / ".snapshot.regen.check.json"
        rc = subprocess.run(["bash", "scripts/gen_status_snapshot.sh", "--output", str(tmp)],
                            cwd=str(root), capture_output=True, text=True).returncode
        if rc == 0 and tmp.exists():
            try:
                rd = json.loads(tmp.read_text(encoding="utf-8"))
                regenerable = all(k in rd for k in sn["required_keys"])
            except Exception:
                regenerable = False
        else:
            regenerable = False
        tmp.unlink(missing_ok=True)
        if not regenerable:
            problems.append("快照不可重生成（gen_status_snapshot.sh 失败或缺字段）")

    fresh_threshold = sn["freshness_hours"]
    need_fresh = require_fresh or (not ci_mode)
    if need_fresh and age_h is not None and age_h > fresh_threshold:
        problems.append(f"age={age_h:.1f}h 超阈 {fresh_threshold}h → 运行 bash scripts/gen_status_snapshot.sh（或本脚本 --refresh）")

    ok = not problems
    mode = "require-fresh" if need_fresh else "structural+regenerable"
    detail = f"mode={mode} · age={'—' if age_h is None else f'{age_h:.1f}h'}"
    if ci_mode:
        detail += f" · regenerable={regenerable}"
    if problems:
        detail += " → " + " ; ".join(problems)
    rec("SNAPSHOT_FRESH", ok, detail)

# ---------- FUZZY_GATE_ZERO（OP-4）----------
hits, exempt = vibe_ssot.fuzzy_scan(root, ssot)
metrics["fuzzy_hits"] = len(hits)
metrics["fuzzy_exempt_pending"] = len(exempt)
ok = len(hits) == 0
detail = f"命中={len(hits)} · 有效豁免区={len(exempt)}(观察项)"
if hits:
    detail += " → " + " ; ".join(f"{h['file']}:{h['line']}" for h in hits[:12])
    if len(hits) > 12:
        detail += f" …(+{len(hits) - 12})"
rec("FUZZY_GATE_ZERO", ok, detail)

# ---------- 渲染 ----------
fail = sum(1 for r in results if not r["ok"])
human = sys.stderr if json_out else sys.stdout
print(f"== AI Vibe 治理确定性门禁 ==（mode={'ci' if ci_mode else 'local'}）", file=human)
print(f"项目根: {root}", file=human)
for r in results:
    print(f"{'✓' if r['ok'] else '✗'} {r['gate']:<16} {r['detail']}", file=human)
print(f"== 结果：{'VIBE GATES PASSED' if not fail else 'VIBE GATES FAILED'} ==", file=human)

if json_out:
    print(json.dumps({
        "status": "failed" if fail else "passed",
        "fail": fail,
        "metrics": metrics,
        "gates": results,
    }, ensure_ascii=False, indent=2))
sys.exit(1 if fail else 0)
PY

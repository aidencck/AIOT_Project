#!/usr/bin/env bash
#
# check_agent_spec.sh — Agent 定义规格门禁（AGENT_SPEC）
#
# 目的：把 .trae/agents/*.md 的「frontmatter 契约 + 工具授权边界 + 注册表一致性」
#       从「无门禁托管」升级为可机械判定，治三处根因：
#         ① Agent 规格漂移（name/description/tools 无统一契约，描述不中文化）；
#         ② 过度授权（只读 Agent 声明写/执行工具，声明集无人校验）；
#         ③ 注册表漂移（REQUIRED_AGENTS 与文件系统实际 Agent 单向下沉，新增/删除无人拦）。
#
# 口径 SSOT：.trae/governance/gates.json → agent_spec（允许集/只读集/注册表/度量字段）。
#           禁止在脚本内重复硬编码工具白名单。
#
# 判据（覆盖率 = 100% 才通过）：
#   A. frontmatter 块（--- 包裹）存在且含 name / description / tools 三个键
#   B. name == 文件名 stem（去引号比较）
#   C. description 含中文且含「触发」（触发词约定，对齐 SKILL_TEMPLATE）
#   D. tools 非空且 ⊆ agent_spec.allowed_tools
#   E. agent_spec.read_only_agents 的 tools ⊆ agent_spec.read_only_tools（只读纪律）
#   F. 文件含契约（Output format / 验收口径）与 cite 证据要求
#   G. {文件系统 Agent 集合} == agent_spec.required_agents（双向集合相等）
#
# 用法：bash scripts/check_agent_spec.sh [--json]
# 退出码：0=通过；1=存在违规；2=SSOT（gates.json → agent_spec）缺失
#
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JSON=0
for _a in "$@"; do
  case "$_a" in
    --json) JSON=1 ;;
    *) echo "未知参数: $_a（用法: bash scripts/check_agent_spec.sh [--json]）" >&2; exit 2 ;;
  esac
done

python3 - "$ROOT" "$JSON" <<'PY'
import json, re, sys
from pathlib import Path

root = Path(sys.argv[1]); json_out = sys.argv[2] == "1"

sys.path.insert(0, str(root / "scripts" / "lib"))
import vibe_ssot  # noqa: E402

ssot = vibe_ssot.load(root)
spec = ssot.get("agent_spec")
if not spec:
    print("[ERROR] gates.json 缺 agent_spec 段（SSOT 未注册，无法判定 Agent 规格）", file=sys.stderr)
    sys.exit(2)

agents_dir = root / spec.get("dir", ".trae/agents")
allowed = set(spec["allowed_tools"])
read_only_tools = set(spec["read_only_tools"])
read_only_agents = set(spec["read_only_agents"])
required = list(spec["required_agents"])
metric = spec.get("metric_field", "agent_spec_coverage")

FM = re.compile(r"^---\s*\n(?P<body>.*?)\n---\s*\n", re.S)
CJK = re.compile(r"[\u4e00-\u9fff]")


def field(fm_body, key):
    m = re.search(rf"^{re.escape(key)}\s*:\s*(?P<v>.+)$", fm_body, re.M)
    return m.group("v").strip() if m else ""


def unquote(s):
    return s.strip().strip('"').strip("'")


files = sorted(agents_dir.glob("*.md"))
present = {f.stem for f in files}
by_agent = {}   # stem -> [reason]

for f in files:
    name = f.stem
    txt = f.read_text(encoding="utf-8", errors="ignore")
    m = FM.search(txt)
    if not m:
        by_agent.setdefault(name, []).append("缺 frontmatter（--- 包裹的元数据块）")
        continue
    fm = m.group("body")
    n = unquote(field(fm, "name"))
    d = field(fm, "description")
    t = field(fm, "tools")
    if n != name:
        by_agent.setdefault(name, []).append(f"name 与文件名不一致：name={n!r} stem={name!r}")
    if not d:
        by_agent.setdefault(name, []).append("description 缺失")
    elif not CJK.search(d) or "触发" not in d:
        by_agent.setdefault(name, []).append("description 缺中文触发词描述（须含中文且含「触发」）")
    if not t:
        by_agent.setdefault(name, []).append("tools 缺失")
    else:
        tset = {x.strip() for x in t.split(",") if x.strip()}
        bad = sorted(tset - allowed)
        if bad:
            by_agent.setdefault(name, []).append(f"tools 超出允许集：{bad}")
        if name in read_only_agents:
            bad_ro = sorted(tset - read_only_tools)
            if bad_ro:
                by_agent.setdefault(name, []).append(f"只读 Agent 不得声明写/执行工具：{bad_ro}")
    if not re.search(r"Output format|验收口径", txt):
        by_agent.setdefault(name, []).append("缺契约（Output format / 验收口径）")
    if "cite" not in txt.lower():
        by_agent.setdefault(name, []).append("缺 cite 证据要求")

missing = sorted(set(required) - present)
extra = sorted(present - set(required))
if missing:
    by_agent.setdefault("(registry)", []).append(f"required_agents 引用了不存在的文件：{missing}")
if extra:
    by_agent.setdefault("(registry)", []).append(f"存在未注册的 Agent 文件：{extra}")

compliant = sorted(n for n in present if n not in by_agent)
coverage = round(len(compliant) / len(present), 4) if present else 1.0
violations = [{"agent": a, "reason": r} for a in sorted(by_agent) for r in by_agent[a]]

if json_out:
    print(json.dumps({
        "gate": "AGENT_SPEC",
        "status": "failed" if violations else "passed",
        "agents_total": len(present),
        "agents_compliant": len(compliant),
        "read_only_agents": sorted(read_only_agents),
        "allowed_tools_count": len(allowed),
        "violations": violations,
        metric: coverage,
    }, ensure_ascii=False, indent=2))
    sys.exit(1 if violations else 0)

print("== Agent 定义规格门禁（AGENT_SPEC）==")
print(f"  SSOT={vibe_ssot.SSOT_RELPATH} → agent_spec · 目录={spec.get('dir', '.trae/agents')} · Agent {len(present)} 个")
print(f"  允许集 {len(allowed)} 项 · 只读集 {len(read_only_tools)} 项 · 只读 Agent {len(read_only_agents)} 个")
for a in sorted(present):
    if a in by_agent:
        print(f"  ✗ {a}")
        for r in by_agent[a]:
            print(f"      - {r}")
    else:
        print(f"  ✓ {a}")
if violations:
    print(f"  {metric}={coverage}")
    print("== 结果：AGENT_SPEC FAIL ==")
    sys.exit(1)
print(f"  ✓ 全部合规 · {metric}={coverage}")
print("== 结果：AGENT_SPEC PASS ==")
sys.exit(0)
PY

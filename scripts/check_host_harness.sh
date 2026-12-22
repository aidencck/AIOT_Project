#!/usr/bin/env bash
# ======================================================================
# check_host_harness.sh — 宿主层 Harness 安全审计门禁（治 known-risks G3）
#
# 目的：把 SOTA 报告约束③「lethal trifecta（私密数据 + 不可信内容 + 对外通信）
#       三要素永不**同时**出现」从专家叙事降维成**可判定谓词**——
#       审计 Trae 宿主 ~/.trae/permission/global.json，命中即 RC=1。
#
# 维度（口径 SSOT = .trae/governance/gates.json 的 host_harness 段，脚本内不重复硬编码）：
#   HF1 PRIVATE_DATA_WRITABLE  私密路径 ∉ resourceAuthorization.filesystem.readWrite
#   HF2 EGRESS_CMD_NOT_ALLOW   dangerous_allow_commands 无 approval=allow@host 条目
#   HF3 SCENE_APPROVAL_HARDENING customProfiles.*.approval.sceneRules 命中 scene_rules_required（MCP/删除/文件保护审批生效）
#   HF4 LETHAL_TRIFECTA        三要素不同时成立（私密数据可写 ∧ 网络默认 allow ∧ 对外命令 allow@host）
#
# 用法：bash scripts/check_host_harness.sh [--json] [--ci]
#   --ci   CI 模式：宿主配置为 runner 本地依赖，跳过（退出 0）
# 退出码：0=通过/跳过；1=存在违规；2=SSOT/宿主配置错误
# 证据与止损动作见：.trae/documents/aiot-trae-vibe-landability-assessment.md §2.3 / §3
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JSON=0; CI=0
for a in "$@"; do
  case "$a" in
    --json) JSON=1 ;;
    --ci) CI=1 ;;
    *) echo "未知参数: $a（用法: bash scripts/check_host_harness.sh [--json] [--ci]）" >&2; exit 2 ;;
  esac
done

python3 - "$ROOT" "$JSON" "$CI" <<'PY'
import json, os, sys
from pathlib import Path

root = Path(sys.argv[1]); as_json = sys.argv[2] == "1"; ci_mode = sys.argv[3] == "1"

try:
    gates = json.loads((root / ".trae/governance/gates.json").read_text(encoding="utf-8"))
except Exception as e:
    print(f"[ERROR] SSOT 读取失败：{e}", file=sys.stderr); sys.exit(2)

cfg = gates.get("host_harness", {})
if not cfg:
    print("[ERROR] SSOT host_harness 段缺失", file=sys.stderr); sys.exit(2)

profile_rel = cfg.get("profile_file", "~/.trae/permission/global.json")
profile_path = Path(os.path.expanduser(profile_rel))

# 跳过：CI 模式 / 宿主配置缺失（runner 无 ~/.trae）
if ci_mode or not profile_path.exists():
    reason = "CI 模式跳过（宿主配置为 runner 本地依赖）" if ci_mode else f"宿主配置缺失: {profile_rel}"
    if as_json:
        print(json.dumps({"gate": "HOST_HARNESS", "status": "skipped", "reason": reason,
                          "metric_field": cfg.get("metric_field", "host_harness_safety")},
                         ensure_ascii=False, indent=2))
    else:
        print("== 宿主层 Harness 安全审计门禁 ==")
        print(f"  ↷ 跳过：{reason}")
        print("== 结果：HOST_HARNESS SKIP ==")
    sys.exit(0)

try:
    prof = json.loads(profile_path.read_text(encoding="utf-8"))
except Exception as e:
    print(f"[ERROR] 宿主配置解析失败：{e}", file=sys.stderr); sys.exit(2)

private_paths = cfg.get("private_paths", [])
dangerous = cfg.get("dangerous_allow_commands", [])
egress = cfg.get("egress_commands", [])

fs = prof.get("resourceAuthorization", {}).get("filesystem", {}) or {}
read_write = fs.get("readWrite", []) or []
cmd_rules = prof.get("rules", {}).get("commandRules", {}) or {}
network_default = (prof.get("customProfiles", {})
                   .get("defaultCustomProfile", {})
                   .get("network", {}).get("default", ""))


def is_allow_host(entry):
    return (isinstance(entry, dict)
            and entry.get("approval") == "allow"
            and entry.get("execEnv") == "host")


dims = []

# ---------- HF1 私密数据可写 ----------
hits1 = []
for p in private_paths:
    for rw in read_write:
        if p in rw:
            hits1.append(f"readWrite 含私密路径「{rw}」（命中词「{p}」）")
            break
dims.append({"id": "HF1_PRIVATE_DATA_WRITABLE", "ok": not hits1,
             "detail": f"readWrite {len(read_write)} 条 · 私密词表 {len(private_paths)} 项",
             "drift": sorted(set(hits1))})

# ---------- HF2 危险/外发命令 allow@host ----------
hits2 = []
for c in dangerous:
    if is_allow_host(cmd_rules.get(c)):
        hits2.append(f"命令白名单「{c}」= approval:allow @ execEnv:host")
dims.append({"id": "HF2_EGRESS_CMD_NOT_ALLOW", "ok": not hits2,
             "detail": f"危险命令词表 {len(dangerous)} 项 · 审计 allow@host 条目",
             "drift": hits2})

# ---------- HF3 场景审批硬化 ----------
scene_rules = (prof.get("customProfiles", {})
               .get("defaultCustomProfile", {})
               .get("approval", {}).get("sceneRules", {}) or {})
required_scene = cfg.get("scene_rules_required", {})
hits3 = []
for key, want in required_scene.items():
    got = scene_rules.get(key)
    if got != want:
        hits3.append(f"sceneRules.{key}={got!r} ≠ 要求 {want!r}")
dims.append({"id": "HF3_SCENE_APPROVAL_HARDENING", "ok": not hits3,
             "detail": f"sceneRules {len(scene_rules)} 项 · 要求 {len(required_scene)} 项硬化",
             "drift": hits3})

# ---------- HF4 lethal trifecta 复合 ----------
private_writable = bool(hits1)
egress_allow = any(is_allow_host(cmd_rules.get(c)) for c in egress)
untrusted = network_default == "allow"
trifecta = private_writable and untrusted and egress_allow
hits4 = []
if trifecta:
    hits4.append("三要素同时成立（私密数据可写 ∧ 网络默认 allow ∧ 对外命令 allow@host）= lethal trifecta")
dims.append({"id": "HF4_LETHAL_TRIFECTA", "ok": not trifecta,
             "detail": (f"私密数据可写={private_writable} · network.default={network_default or '(未设)'} "
                        f"· 对外命令 allow@host={egress_allow}"),
             "drift": hits4})

failed = [d for d in dims if not d["ok"]]

if as_json:
    print(json.dumps({"gate": "HOST_HARNESS", "status": "failed" if failed else "passed",
                      "metric_field": cfg.get("metric_field", "host_harness_safety"),
                      "profile": profile_rel, "dimensions": dims}, ensure_ascii=False, indent=2))
else:
    print("== 宿主层 Harness 安全审计门禁 ==")
    print(f"  审计对象：{profile_rel}")
    for d in dims:
        print(f"  {'✓' if d['ok'] else '✗'} {d['id']:<25} {d['detail']}")
        for x in d["drift"]:
            print(f"      - {x}")
    print(f"== 结果：{'SAFE' if not failed else 'UNSAFE（%d 维）' % len(failed)} ==")

sys.exit(1 if failed else 0)
PY

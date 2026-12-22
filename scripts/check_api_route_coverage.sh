#!/usr/bin/env bash
# ======================================================================
# check_api_route_coverage.sh — 网关路由 ↔ manifest 双向覆盖门禁（api_route）
#
# 目的：把「Spring Cloud Gateway 路由谓词」与「Controller 源派生的端点清单（manifest）」
#       的一致性升级为**可判定谓词**——路由死区（恒 404）/ 端点未路由 / 内部接口被路由
#       三类缺陷漂移即 RC=1，供 CI job `doc-code-drift-guard` 阻断。
#
# 三维判据（口径 SSOT = .trae/governance/gates.json 的 drift.api_route 段，脚本内不重复硬编码路径/allowlist）：
#   UNROUTED         manifest 中**非内部**端点（非 internal_prefix 前缀）若无任何谓词 base
#                    命中（base = 谓词段去 `/**` 前缀化）→ 判「端点未路由」→ RC=1，
#                    除非命中 unrouted_allowlist（有意不路由，如内部入站通道）。
#   DEAD_ROUTE       `/api/` 开头的谓词段其下**无任何** manifest 端点 → 判「死路由」（恒 404）
#                    → RC=1，除非命中 dead_route_allowlist（有意保留，如将落地的登录谓词）。
#   INTERNAL_EXPOSED internal_prefix 被任一谓词 base 命中 → 判「内部接口被路由」→ RC=1
#                    （安全边界：`/api/v1/internal/**` 绝不可经网关对外路由）。
#
# 用法：bash scripts/check_api_route_coverage.sh
# 退出码：0=无漂移；1=存在漂移；2=SSOT/参数错误
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
for _a in "$@"; do
  echo "未知参数: $_a（用法: bash scripts/check_api_route_coverage.sh）" >&2; exit 2
done

python3 - "$ROOT" <<'PY'
import json, re, sys
from pathlib import Path

root = Path(sys.argv[1])

# ---------- 读取 SSOT 配置（禁硬编码）----------
try:
    gates = json.loads((root / ".trae/governance/gates.json").read_text(encoding="utf-8"))
    cfg = gates["drift"]["api_route"]
except Exception as e:
    print(f"[API_ROUTE] ERROR SSOT 读取失败（.trae/governance/gates.json → drift.api_route）：{e}", file=sys.stderr)
    sys.exit(2)

gateway_rel = cfg["gateway_config"]
manifest_rel = cfg["manifest"]
internal_prefix = cfg.get("internal_prefix", "/api/v1/internal/")
unrouted_allow = list(cfg.get("unrouted_allowlist", []))
dead_allow = list(cfg.get("dead_route_allowlist", []))

internal_root = internal_prefix.rstrip("/")


def base_of(seg):
    """谓词段/allowlist 项去 `/**`（或 `/*`）前缀化：/api/v1/devices/** -> /api/v1/devices。"""
    b = seg.strip()
    b = re.sub(r"/\*\*$", "", b)
    b = re.sub(r"/\*$", "", b)
    if len(b) > 1:
        b = b.rstrip("/")
    return b or "/"


def covers(path, base):
    """路径是否落在谓词 base 前缀下（base 自身或 base/ 子路径）。"""
    if path == base:
        return True
    return path.startswith(base.rstrip("/") + "/")


def allow_hit(path, allowlist):
    for a in allowlist:
        if covers(path, base_of(a)):
            return True
    return False


def exposes_internal(base):
    """谓词 base 是否命中 internal 前缀（自身/其后代/其祖先）。"""
    if base == internal_root:
        return True
    if base.startswith(internal_root + "/"):
        return True
    if internal_root.startswith(base.rstrip("/") + "/"):
        return True
    return False


# ---------- 加载 manifest 端点 ----------
manifest_path = root / manifest_rel
try:
    endpoints = json.loads(manifest_path.read_text(encoding="utf-8")).get("endpoints", [])
except Exception as e:
    print(f"[API_ROUTE] ERROR manifest 解析失败：{manifest_rel}：{e}", file=sys.stderr)
    sys.exit(2)
paths = sorted({e["path"] for e in endpoints})

# ---------- 解析网关谓词 ----------
try:
    gw_text = (root / gateway_rel).read_text(encoding="utf-8")
except Exception as e:
    print(f"[API_ROUTE] ERROR 网关配置读取失败：{gateway_rel}：{e}", file=sys.stderr)
    sys.exit(2)

segments = []
for m in re.finditer(r"Path\s*=\s*([^\n#]+)", gw_text):
    for seg in m.group(1).split(","):
        seg = seg.strip().strip('"').strip("'").strip()
        if seg:
            segments.append(seg)
if not segments:
    print(f"[API_ROUTE] ERROR 未从 {gateway_rel} 解析到任何 Path= 谓词段", file=sys.stderr)
    sys.exit(2)

bases = sorted({base_of(s) for s in segments})

dims = []  # {"id","ok","detail","drift":[..]}

# ---------- UNROUTED：非内部端点须被任一谓词覆盖 ----------
unrouted = []
for p in paths:
    if p.startswith(internal_prefix):
        continue  # 内部接口，有意不路由
    if any(covers(p, b) for b in bases):
        continue
    if allow_hit(p, unrouted_allow):
        continue
    unrouted.append(f"{p} 未被任何路由谓词覆盖（且不在 unrouted_allowlist）")
dims.append({
    "id": "UNROUTED", "ok": not unrouted,
    "detail": f"非内部端点 {len([p for p in paths if not p.startswith(internal_prefix)])} 个 / 谓词 base {len(bases)} 个",
    "drift": unrouted,
})

# ---------- DEAD_ROUTE：`/api/` 谓词段须覆盖 ≥1 个 manifest 端点 ----------
dead = []
for seg in sorted(set(segments)):
    if not seg.startswith("/api/"):
        continue  # 非 /api/ 谓词（如 /admin 静态 UI）不参与死路由判定
    b = base_of(seg)
    if any(covers(p, b) for p in paths):
        continue
    if allow_hit(b, dead_allow):
        continue
    dead.append(f"{seg} 其下无任何 manifest 端点（恒 404 死路由，且不在 dead_route_allowlist）")
dims.append({
    "id": "DEAD_ROUTE", "ok": not dead,
    "detail": f"`/api/` 谓词段 {len([s for s in set(segments) if s.startswith('/api/')])} 个",
    "drift": dead,
})

# ---------- INTERNAL_EXPOSED：internal 前缀不可被任何谓词命中 ----------
exposed = []
for b in bases:
    if exposes_internal(b):
        exposed.append(f"谓词 base {b} 命中内部前缀 {internal_prefix}（内部接口被网关路由）")
dims.append({
    "id": "INTERNAL_EXPOSED", "ok": not exposed,
    "detail": f"内部前缀 {internal_prefix} 与 {len(bases)} 个谓词 base 比对",
    "drift": exposed,
})

# ---------- 渲染 ----------
failed = [d for d in dims if not d["ok"]]
print("== 网关路由 ↔ manifest 覆盖门禁（api_route）==")
print(f"  网关配置={gateway_rel} · manifest={manifest_rel}（{len(paths)} 端点）· 谓词段 {len(segments)} 个")
for d in dims:
    print(f"[API_ROUTE] {'✓' if d['ok'] else '✗'} {d['id']:<16} {d['detail']}")
    for x in d["drift"]:
        print(f"[API_ROUTE]     - {x}")
print(f"[API_ROUTE] 结果：{'NO DRIFT' if not failed else 'DRIFT DETECTED（%d 维）' % len(failed)}")

sys.exit(1 if failed else 0)
PY

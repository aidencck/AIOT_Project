#!/usr/bin/env bash
# ======================================================================
# check_api_doc_drift.sh — API 契约↔文档漂移门禁（api_doc）
#
# 目的：把「Controller 源 = API 契约唯一事实源」升级为**可判定谓词**——以
#       scripts/gen_api_manifest.py 从 Controller 源派生的端点清单（manifest）为 SSOT，
#       比对文档中出现的 /api/... 端点；漂移即 RC=1，供 CI job `doc-code-drift-guard` 阻断。
#
# 七维判据（口径 SSOT = .trae/governance/gates.json 的 drift.api_doc 段，脚本内不重复硬编码路径/阈值）：
#   STALE     manifest 与 Controller 源一致（复用 python3 scripts/gen_api_manifest.py --check）
#   GHOST     文档出现的 /api/... 端点必须存在于 manifest（`**` 通配按前缀放行），
#             否则判「文档虚构端点」→ RC=1；ghost_allowlist 为显式豁免。
#   COVERAGE  被 ≥1 文档引用的 manifest 端点（按 path 归并）/ 总端点数 ≥ min_coverage，
#             否则判「契约未落文档」→ RC=1（docs/api_index.md 为全端点索引载体，保证 =1.0）。
#   METHOD    文档声明的 (METHOD, path)（`| METHOD | `/path` |` 表格行）须与 manifest 的
#             (http_method, path) 一致，否则判 METHOD_MISMATCH → RC=1；method_allowlist 为豁免，
#             method_dim_enabled=false 关停。通配/未匹配 path 交由 GHOST 维，避免重复判定。
#   OPENAPI_DEF     manifest.services 中每个 has_controllers=true 的服务其 openapi_definition
#                   必须为 true（源=各服务 *Application.java 的类级 @OpenAPIDefinition），否则列出缺失服务 → RC=1。
#   INTERNAL_HIDDEN manifest 端点 path 以 internal_path_prefixes 任一前缀开头的 Controller，
#                   其类级 @Hidden 必须为 true，否则列出未 @Hidden 的内部 Controller → RC=1。
#   SECURITY        非 hidden 且 path 不匹配 public_paths_source（网关 BASE_WHITELIST，`**` 通配按前缀、
#                   其余精确匹配）的端点，其所属 Controller 类级 @SecurityRequirement 必须为 true，
#                   否则列出未标注 @SecurityRequirement 的受保护 Controller → RC=1。
#   （后三维由 openapi_def_dim_enabled / internal_hidden_dim_enabled / security_dim_enabled 独立开关控制）
#
# 用法：bash scripts/check_api_doc_drift.sh
# 退出码：0=无漂移；1=存在漂移；2=SSOT/参数错误
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
for _a in "$@"; do
  echo "未知参数: $_a（用法: bash scripts/check_api_doc_drift.sh）" >&2; exit 2
done

python3 - "$ROOT" <<'PY'
import json, re, subprocess, sys
from pathlib import Path

root = Path(sys.argv[1])

# ---------- 读取 SSOT 配置（禁硬编码）----------
try:
    gates = json.loads((root / ".trae/governance/gates.json").read_text(encoding="utf-8"))
    cfg = gates["drift"]["api_doc"]
except Exception as e:
    print(f"[API_DOC_DRIFT] ERROR SSOT 读取失败（.trae/governance/gates.json → drift.api_doc）：{e}", file=sys.stderr)
    sys.exit(2)

manifest_rel = cfg["manifest"]
generator_rel = cfg["generator"]
doc_globs = cfg.get("doc_globs", ["docs/api_*.md"])
legacy_docs = cfg.get("legacy_docs", [])
min_coverage = float(cfg.get("min_coverage", 1.0))
ghost_allowlist = set(cfg.get("ghost_allowlist", []))
method_enabled = bool(cfg.get("method_dim_enabled", True))
method_allowlist = set(cfg.get("method_allowlist", []))
openapi_def_enabled = bool(cfg.get("openapi_def_dim_enabled", True))
internal_path_prefixes = list(cfg.get("internal_path_prefixes", ["/api/v1/internal/", "/api/v1/mqtt"]))
internal_hidden_enabled = bool(cfg.get("internal_hidden_dim_enabled", True))
security_enabled = bool(cfg.get("security_dim_enabled", True))
public_paths_source = cfg.get("public_paths_source", "")

dims = []  # {"id","ok","detail","drift":[..]}


def load_public_patterns(rel):
    """从公开路径 SSOT（网关 GatewaySecurityConfig.java）解析 BASE_WHITELIST 内的字符串模式。"""
    if not rel:
        return None
    p = root / rel
    if not p.is_file():
        return None
    text = p.read_text(encoding="utf-8", errors="ignore")
    m = re.search(r"BASE_WHITELIST\s*=\s*List\.of\s*\((.*?)\)", text, re.S)
    if not m:
        return []
    return re.findall(r'"([^"]*)"', m.group(1))


def path_is_public(path, patterns):
    """path 是否命中任一公开模式：`/xxx/**` 按前缀匹配，其余精确匹配。"""
    for pat in patterns:
        if pat.endswith("/**"):
            base = pat[:-3].rstrip("/")
            if path == base or path.startswith(base + "/"):
                return True
        elif pat == path:
            return True
    return False

# ---------- 采集文档集 ----------
docs = set()
for pat in doc_globs:
    docs.update(p for p in root.glob(pat) if p.is_file())
for rel in legacy_docs:
    p = root / rel
    if p.is_file():
        docs.add(p)
docs = sorted(docs)

# 文档中出现的 /api/... 端点 token（非法：? # 空白 引号 反引号 等终止符；保留 {}$* 以支持路径变量与通配）
DOC_RE = re.compile(r"(?<![A-Za-z0-9_./-])/api/[A-Za-z0-9_\-{}$*/]+")


def scan_doc(path):
    out = set()
    for line in path.read_text(encoding="utf-8", errors="ignore").splitlines():
        for tok in DOC_RE.findall(line):
            out.add(tok)
    return out


doc_paths = {}  # Path -> set(端点点)
for d in docs:
    doc_paths[d] = scan_doc(d)

# ---------- 加载 manifest ----------
manifest_path = root / manifest_rel
endpoints = None
manifest_services = []
if manifest_path.is_file():
    try:
        data = json.loads(manifest_path.read_text(encoding="utf-8"))
        endpoints = data.get("endpoints", [])
        manifest_services = data.get("services", [])
    except Exception as e:
        print(f"[API_DOC_DRIFT] ERROR manifest 解析失败：{manifest_rel}：{e}", file=sys.stderr)
        sys.exit(2)

# ---------- STALE：manifest 与 Controller 源一致 ----------
rc = subprocess.run(["python3", generator_rel, "--check"],
                    cwd=str(root), capture_output=True, text=True).returncode
dims.append({
    "id": "STALE", "ok": rc == 0,
    "detail": f"{generator_rel} --check rc={rc}",
    "drift": [] if rc == 0 else [f"manifest {manifest_rel} 与 Controller 源不一致 → 运行 `python3 {generator_rel}` 修正"],
})

if endpoints is None:
    missing = f"manifest {manifest_rel} 缺失或不可读"
    dims.append({"id": "GHOST", "ok": False, "detail": missing, "drift": [missing]})
    dims.append({"id": "COVERAGE", "ok": False, "detail": missing, "drift": [missing]})
    dims.append({"id": "OPENAPI_DEF", "ok": False, "detail": missing, "drift": [missing]})
    dims.append({"id": "INTERNAL_HIDDEN", "ok": False, "detail": missing, "drift": [missing]})
    dims.append({"id": "SECURITY", "ok": False, "detail": missing, "drift": [missing]})
else:
    manifest_paths = {e["path"] for e in endpoints}

    # ---------- GHOST：文档端点必须存在 ----------
    ghost = []
    for d in docs:
        rel = str(d.relative_to(root))
        for p in sorted(doc_paths[d]):
            if "*" in p:  # 通配：按前缀放行，仅当无任何 manifest 端点命中前缀才判 ghost
                prefix = p.split("*")[0].rstrip("/")
                if not any(mp == prefix or mp.startswith(prefix + "/") for mp in manifest_paths):
                    ghost.append(f"{rel}: 通配端点 {p} 无匹配的 manifest 端点")
                continue
            if p in manifest_paths or p in ghost_allowlist:
                continue
            ghost.append(f"{rel}: {p} 不在 manifest（文档虚构端点）")
    dims.append({
        "id": "GHOST", "ok": not ghost,
        "detail": f"扫描 {len(docs)} 文档 / 端点去重后比对 {len(manifest_paths)} manifest 端点",
        "drift": ghost,
    })

    # ---------- COVERAGE：manifest 端点须被 ≥1 文档引用 ----------
    referenced = set()
    for d in docs:
        for p in doc_paths[d]:
            if "*" not in p:
                referenced.add(p)
    # 非 /api/ 路径（如 Spring 静态资源重定向 /admin）不被 /api/ 正则捕获，
    # 用边界精确匹配补全「是否被文档引用」的判定（防 /api/v1/admin/** 误命中 /admin）
    doc_texts = {d: d.read_text(encoding="utf-8", errors="ignore") for d in docs}
    for mp in manifest_paths:
        if mp in referenced:
            continue
        rx = re.compile(r"(?<![\w/.-])" + re.escape(mp) + r"(?![\w/.-])")
        if any(rx.search(t) for t in doc_texts.values()):
            referenced.add(mp)
    covered = [e for e in endpoints if e["path"] in referenced]
    total = len(endpoints)
    coverage = round(len(covered) / total, 4) if total else 1.0
    cov_ok = coverage >= min_coverage
    uncovered = sorted({e["path"] for e in endpoints if e["path"] not in referenced})
    cov_drift = [] if cov_ok else [
        f"覆盖 {len(covered)}/{total}={coverage} < min_coverage={min_coverage}",
    ]
    if uncovered:
        cov_drift.append(f"未被任何文档引用的端点数={len(uncovered)}（示例：{uncovered[:5]}）")
    dims.append({
        "id": "COVERAGE", "ok": cov_ok,
        "detail": f"端点覆盖 {len(covered)}/{total}={coverage}（阈值 {min_coverage}）",
        "drift": cov_drift,
    })

    # ---------- METHOD：文档声明的 (METHOD, path) 须与 manifest 的 http_method 一致 ----------
    # 解析形如 `| <METHOD> | ` + 反引号包裹的 path 的表格行；仅对能按 path 精确匹配的行判定，
    # 通配路径（含 *）与未匹配 path 交由 GHOST 维处理，避免重复判定。
    method_drift = []
    if method_enabled:
        manifest_methods = {}
        for e in endpoints:
            manifest_methods.setdefault(e["path"], set()).add(e["http_method"])
        row_re = re.compile(r"^\|\s*(GET|POST|PUT|DELETE|PATCH|HEAD|OPTIONS|TRACE)\s*\|\s*`([^`]+)`")
        for d in docs:
            rel = str(d.relative_to(root))
            for line in d.read_text(encoding="utf-8", errors="ignore").splitlines():
                m = row_re.match(line.strip())
                if not m:
                    continue
                meth, path = m.group(1), m.group(2).strip()
                if "*" in path or path not in manifest_methods:
                    continue
                if meth in manifest_methods[path]:
                    continue
                if f"{meth} {path}" in method_allowlist or path in method_allowlist:
                    continue
                method_drift.append(
                    f"{rel}: 文档声明 {meth} {path}，manifest 为 {sorted(manifest_methods[path])}（METHOD_MISMATCH）")
    dims.append({
        "id": "METHOD", "ok": not method_drift,
        "detail": "method_dim_enabled=false（关停）" if not method_enabled
                  else f"逐行解析文档 `| METHOD | `/path` |` 表格，按 path 精确匹配 manifest 方法",
        "drift": method_drift,
    })

    # ---------- OPENAPI_DEF：含 Controller 的服务须有类级 @OpenAPIDefinition ----------
    if openapi_def_enabled:
        svc_with_ctrl = [s for s in manifest_services if s.get("has_controllers")]
        miss_def = [s["service"] for s in svc_with_ctrl if not s.get("openapi_definition")]
        dims.append({
            "id": "OPENAPI_DEF", "ok": not miss_def,
            "detail": f"含 Controller 的服务 {len(svc_with_ctrl)} 个须有类级 @OpenAPIDefinition",
            "drift": [f"{s} 缺类级 @OpenAPIDefinition（{len([e for e in endpoints if e['service'] == s])} 个端点）"
                      for s in miss_def],
        })
    else:
        dims.append({"id": "OPENAPI_DEF", "ok": True, "detail": "openapi_def_dim_enabled=false（关停）", "drift": []})

    # ---------- INTERNAL_HIDDEN：内部前缀下的 Controller 须类级 @Hidden ----------
    if internal_hidden_enabled:
        internal_bad = {}
        for e in endpoints:
            if any((e.get("path") or "").startswith(pref) for pref in internal_path_prefixes):
                if not e.get("hidden"):
                    internal_bad[(e["service"], e["controller"])] = e.get("java_file", "")
        dims.append({
            "id": "INTERNAL_HIDDEN", "ok": not internal_bad,
            "detail": f"内部前缀 {internal_path_prefixes} 下的 Controller 须类级 @Hidden",
            "drift": [f"{svc}/{ctrl}（{jf}）未 @Hidden" for (svc, ctrl), jf in sorted(internal_bad.items())],
        })
    else:
        dims.append({"id": "INTERNAL_HIDDEN", "ok": True,
                     "detail": "internal_hidden_dim_enabled=false（关停）", "drift": []})

    # ---------- SECURITY：受保护（非 hidden ∧ 非公开）端点的 Controller 须类级 @SecurityRequirement ----------
    if security_enabled:
        public_patterns = load_public_patterns(public_paths_source)
        if public_patterns is None:
            dims.append({
                "id": "SECURITY", "ok": False,
                "detail": f"公开路径 SSOT 不可读：{public_paths_source}",
                "drift": [f"公开路径 SSOT 不可读或未配置：{public_paths_source}（无法判定受保护端点）"],
            })
        else:
            sec_bad = {}
            for e in endpoints:
                if e.get("hidden"):
                    continue
                if path_is_public(e.get("path") or "", public_patterns):
                    continue
                if not e.get("security"):
                    sec_bad[(e["service"], e["controller"])] = e.get("java_file", "")
            dims.append({
                "id": "SECURITY", "ok": not sec_bad,
                "detail": f"受保护（非 hidden ∧ 非公开 {len(public_patterns)} 模式）端点所属 Controller 须类级 @SecurityRequirement",
                "drift": [f"{svc}/{ctrl}（{jf}）未标注类级 @SecurityRequirement"
                          for (svc, ctrl), jf in sorted(sec_bad.items())],
            })
    else:
        dims.append({"id": "SECURITY", "ok": True, "detail": "security_dim_enabled=false（关停）", "drift": []})

# ---------- 渲染 ----------
failed = [d for d in dims if not d["ok"]]
print("== API 契约↔文档漂移门禁（api_doc）==")
for d in dims:
    print(f"[API_DOC_DRIFT] {'✓' if d['ok'] else '✗'} {d['id']:<16} {d['detail']}")
    for x in d["drift"]:
        print(f"[API_DOC_DRIFT]     - {x}")
print(f"[API_DOC_DRIFT] 结果：{'NO DRIFT' if not failed else 'DRIFT DETECTED（%d 维）' % len(failed)}")

sys.exit(1 if failed else 0)
PY

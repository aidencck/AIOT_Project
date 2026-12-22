#!/usr/bin/env bash
# ======================================================================
# check_api_doc_drift.sh — API 契约↔文档漂移门禁（api_doc）
#
# 目的：把「Controller 源 = API 契约唯一事实源」升级为**可判定谓词**——以
#       scripts/gen_api_manifest.py 从 Controller 源派生的端点清单（manifest）为 SSOT，
#       比对文档中出现的 /api/... 端点；漂移即 RC=1，供 CI job `doc-code-drift-guard` 阻断。
#
# 三维判据（口径 SSOT = .trae/governance/gates.json 的 drift.api_doc 段，脚本内不重复硬编码路径/阈值）：
#   STALE     manifest 与 Controller 源一致（复用 python3 scripts/gen_api_manifest.py --check）
#   GHOST     文档出现的 /api/... 端点必须存在于 manifest（`**` 通配按前缀放行），
#             否则判「文档虚构端点」→ RC=1；ghost_allowlist 为显式豁免。
#   COVERAGE  被 ≥1 文档引用的 manifest 端点（按 path 归并）/ 总端点数 ≥ min_coverage，
#             否则判「契约未落文档」→ RC=1（docs/api_index.md 为全端点索引载体，保证 =1.0）。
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

dims = []  # {"id","ok","detail","drift":[..]}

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
if manifest_path.is_file():
    try:
        endpoints = json.loads(manifest_path.read_text(encoding="utf-8")).get("endpoints", [])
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

# ---------- 渲染 ----------
failed = [d for d in dims if not d["ok"]]
print("== API 契约↔文档漂移门禁（api_doc）==")
for d in dims:
    print(f"[API_DOC_DRIFT] {'✓' if d['ok'] else '✗'} {d['id']:<9} {d['detail']}")
    for x in d["drift"]:
        print(f"[API_DOC_DRIFT]     - {x}")
print(f"[API_DOC_DRIFT] 结果：{'NO DRIFT' if not failed else 'DRIFT DETECTED（%d 维）' % len(failed)}")

sys.exit(1 if failed else 0)
PY

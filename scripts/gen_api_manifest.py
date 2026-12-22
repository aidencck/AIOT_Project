#!/usr/bin/env python3
"""AIoT API 契约清单生成器：从 Controller 源派生 API 端点清单（SSOT）。

职责：扫描 **/src/main/java/**/controller/*Controller.java，抽取类级 @RequestMapping
基础路径与方法级 @GetMapping/@PostMapping/@PutMapping/@DeleteMapping/@PatchMapping
（支持 @RequestMapping(method=...)、path/value 数组、{} 路径变量、类级无前缀），
派生出 **确定性** 端点清单 scripts/lib/api_endpoints.json（禁手改）。

端点字段：service(模块目录名) / controller(类名) / http_method / path(归一化，以 / 开头)
          / java_file(仓库相对路径) / line(方法级注解所在行)
          / tag(类级是否含 @Tag() / hidden(类级是否含 @Hidden) / security(类级是否含 @SecurityRequirement()
          —— 三者均为 Controller **类级**注解事实，同 Controller 的所有端点取值一致)。

清单顶层另含服务级事实 services：扫描各服务 **/src/main/java/**/*Application.java，登记
          { service(模块目录名) / openapi_definition(该类是否含 @OpenAPIDefinition) /
          has_controllers(该服务是否含被扫描到的 Controller) }（按 service 排序，确定性）。

同时派生全端点索引 docs/api_index.md（供 `check_api_doc_drift.sh` 的 COVERAGE=1.0 引用），
末尾附「含 Controller 的服务是否均有 @OpenAPIDefinition」核对表；
`--check` 时两者均须与源一致，任一漂移即退出码 1。

输出确定性：端点按 (service, path, http_method, controller, line) 排序，services 按 service 排序，
均不含时间戳，保证 `--check` 可复现。

用法：
  python3 scripts/gen_api_manifest.py            # 生成/修正清单 + 索引
  python3 scripts/gen_api_manifest.py --check    # 仅校验，漂移则退出码 1（CI 门禁）
  python3 scripts/gen_api_manifest.py --out <p>  # 覆盖清单路径
  python3 scripts/gen_api_manifest.py --index <p># 覆盖索引路径
退出码：0=一致/已写入；1=--check 时存在漂移；2=参数错误
"""
import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_OUT = ROOT / "scripts" / "lib" / "api_endpoints.json"
DEFAULT_INDEX = ROOT / "docs" / "api_index.md"
INDEX_HEADER = "<!-- AIOT-GEN: api-index (source: scripts/lib/api_endpoints.json) -->"
CLASS_GLOB = "**/src/main/java/**/controller/*Controller.java"
APP_GLOB = "**/src/main/java/**/*Application.java"

# 类级注解事实探测（仅匹配「类声明之前」的文本，即 Controller 类级注解区）
TAG_RE = re.compile(r"@Tag\s*\(")
HIDDEN_RE = re.compile(r"@Hidden\b")
SECURITY_RE = re.compile(r"@SecurityRequirement\s*\(")
OPENAPI_DEF_RE = re.compile(r"@OpenAPIDefinition\b")

MAPPING_HTTP = {
    "GetMapping": "GET",
    "PostMapping": "POST",
    "PutMapping": "PUT",
    "DeleteMapping": "DELETE",
    "PatchMapping": "PATCH",
}
ANNOT_RE = re.compile(
    r"@(RequestMapping|GetMapping|PostMapping|PutMapping|DeleteMapping|PatchMapping)\b"
)
STRING_RE = re.compile(r'"([^"]*)"')
CLASS_DECL_RE = re.compile(r"\b(?:class|interface|enum|record)\s+(\w+)")


def _match_paren(text, open_idx):
    """返回与 text[open_idx]='(' 匹配的 ')' 下标；未闭合返回 -1（跳过字符串与转义）。"""
    depth = 0
    in_str = False
    i = open_idx
    while i < len(text):
        c = text[i]
        if in_str:
            if c == "\\":
                i += 2
                continue
            if c == '"':
                in_str = False
        else:
            if c == '"':
                in_str = True
            elif c == "(":
                depth += 1
            elif c == ")":
                depth -= 1
                if depth == 0:
                    return i
        i += 1
    return -1


def _iter_annotations(text):
    """产出 (注解名, 参数串, 起始下标, 行号)。"""
    for m in ANNOT_RE.finditer(text):
        name = m.group(1)
        j = m.end()
        while j < len(text) and text[j] in " \t\r\n":
            j += 1
        args = ""
        if j < len(text) and text[j] == "(":
            close = _match_paren(text, j)
            if close != -1:
                args = text[j + 1:close]
        line = text.count("\n", 0, m.start()) + 1
        yield name, args, m.start(), line


def _first_top_token(s):
    """截取 s 中首个顶层（括号/引号外）逗号之前的片段。"""
    depth = 0
    in_str = False
    res = []
    i = 0
    while i < len(s):
        c = s[i]
        if in_str:
            res.append(c)
            if c == "\\" and i + 1 < len(s):
                res.append(s[i + 1])
                i += 2
                continue
            if c == '"':
                in_str = False
            i += 1
            continue
        if c == '"':
            in_str = True
            res.append(c)
        elif c in "([{":
            depth += 1
            res.append(c)
        elif c in ")]}":
            depth -= 1
            res.append(c)
        elif c == "," and depth == 0:
            break
        else:
            res.append(c)
        i += 1
    return "".join(res).strip()


def _extract_paths(args):
    """从注解参数串抽取路径字面量列表（支持 value=/path=/位置数组）。"""
    if not args or not args.strip():
        return []
    seg = None
    for key in ("path", "value"):
        m = re.search(rf"(?<![\w]){key}\s*=", args)
        if m:
            seg = _first_top_token(args[m.end():])
            break
    if seg is None:
        seg = args  # 位置参数形式
    return STRING_RE.findall(seg)


def _extract_methods(name, args):
    """返回 HTTP 方法列表；@RequestMapping 支持 method=RequestMethod.X（含数组）。"""
    if name in MAPPING_HTTP:
        return [MAPPING_HTTP[name]]
    ms = re.findall(r"RequestMethod\.(\w+)", args or "")
    if ms:
        return list(dict.fromkeys(ms))
    return ["ANY"]


def _normalize(base, method):
    """拼接 base + method 并归一化：补前导 /、折叠 //、去尾 /（根除外）。"""
    base = (base or "").strip()
    method = (method or "").strip()
    if base and not base.startswith("/"):
        base = "/" + base
    if method and not method.startswith("/"):
        method = "/" + method
    p = base + method
    p = re.sub(r"/{2,}", "/", p)
    if len(p) > 1:
        p = p.rstrip("/")
    if not p.startswith("/"):
        p = "/" + p
    return p or "/"


def parse_file(fp):
    rel = fp.relative_to(ROOT)
    service = rel.parts[0]
    text = fp.read_text(encoding="utf-8")
    m = CLASS_DECL_RE.search(text)
    controller = m.group(1) if m else fp.stem
    class_pos = m.start() if m else len(text)

    # 类级注解事实：仅在类声明之前的文本中探测（避免误判方法级注解）
    class_prefix = text[:class_pos]
    flag_tag = bool(TAG_RE.search(class_prefix))
    flag_hidden = bool(HIDDEN_RE.search(class_prefix))
    flag_security = bool(SECURITY_RE.search(class_prefix))

    class_base = None
    method_annots = []
    for name, args, start, line in _iter_annotations(text):
        if start < class_pos:
            if name == "RequestMapping" and class_base is None:
                class_base = _extract_paths(args)
        else:
            method_annots.append((name, args, line))
    bases = class_base if class_base else [""]

    endpoints = []
    for name, args, line in method_annots:
        mpaths = _extract_paths(args) or [""]
        for b in bases:
            for mp in mpaths:
                path = _normalize(b, mp)
                for hm in _extract_methods(name, args):
                    endpoints.append({
                        "service": service,
                        "controller": controller,
                        "http_method": hm,
                        "path": path,
                        "java_file": str(rel).replace("\\", "/"),
                        "line": line,
                        "tag": flag_tag,
                        "hidden": flag_hidden,
                        "security": flag_security,
                    })
    return endpoints


def scan_services(controller_services):
    """扫描各服务 *Application.java，派生服务级事实（确定性，按 service 排序）。

    has_controllers 依据端点扫描结果（controller_services）判定；
    同一模块含多个 *Application.java 时按 service 去重并取 @OpenAPIDefinition 的逻辑或。
    """
    acc = {}
    for fp in sorted(ROOT.glob(APP_GLOB)):
        service = fp.relative_to(ROOT).parts[0]
        has_def = bool(OPENAPI_DEF_RE.search(fp.read_text(encoding="utf-8")))
        entry = acc.get(service)
        if entry is None:
            acc[service] = {
                "service": service,
                "openapi_definition": has_def,
                "has_controllers": service in controller_services,
            }
        else:
            entry["openapi_definition"] = entry["openapi_definition"] or has_def
    return [acc[k] for k in sorted(acc)]


def build():
    files = sorted(ROOT.glob(CLASS_GLOB))
    endpoints = []
    for fp in files:
        endpoints.extend(parse_file(fp))
    endpoints.sort(key=lambda e: (e["service"], e["path"], e["http_method"], e["controller"], e["line"]))
    services = scan_services({e["service"] for e in endpoints})
    data = {
        "_comment": ("AIOT-GEN: api-endpoints（source: **/src/main/java/**/controller/*Controller.java）。"
                     "由 scripts/gen_api_manifest.py 生成，禁止手改。"
                     "顶层键序：count/services/endpoints；endpoint 键序："
                     "service/controller/http_method/path/java_file/line/tag/hidden/security；"
                     "services 元素键序：service/openapi_definition/has_controllers。"),
        "count": len(endpoints),
        "services": services,
        "endpoints": endpoints,
    }
    return json.dumps(data, ensure_ascii=False, indent=2) + "\n", endpoints, services


def build_index_md(endpoints, services):
    """由端点清单派生 docs/api_index.md（全端点索引，供 COVERAGE 维引用）。"""
    services_map = {}
    for e in endpoints:
        services_map.setdefault(e["service"], []).append(e)
    head = "\n".join([
        INDEX_HEADER,
        "",
        "# API 端点索引（AIOT-GEN 派生，禁手改）",
        "",
        "本索引由 `scripts/gen_api_manifest.py` 从各服务 Controller 源（`**/src/main/java/**/controller/*Controller.java`）派生，",
        "是 API 契约的**全端点视图**，供 `scripts/check_api_doc_drift.sh` 做 COVERAGE=1.0 校验。修改 Controller 后须重跑生成器并同步本文件。",
        "",
        f"端点总数：**{len(endpoints)}**，服务数：**{len(services_map)}**。",
    ]) + "\n\n"
    blocks = []
    for svc in sorted(services_map):
        eps = services_map[svc]
        block = [f"## {svc}（{len(eps)}）", "", "| Method | Path | Controller |", "| --- | --- | --- |"]
        block += [f"| {e['http_method']} | `{e['path']}` | `{e['controller']}` |" for e in eps]
        blocks.append("\n".join(block))

    # 服务级 OpenAPI 定义核对（含 Controller 的服务是否均有类级 @OpenAPIDefinition）
    svc_with_ctrl = [s for s in services if s["has_controllers"]]
    all_have_def = all(s["openapi_definition"] for s in svc_with_ctrl) if svc_with_ctrl else True
    def_lines = [
        "## 服务 OpenAPI 定义核对（含 Controller 的服务）",
        "",
        "含 Controller 的服务是否均有类级 `@OpenAPIDefinition`（SSOT：各服务 `*Application.java`）："
        + ("**是**（全部齐备）。" if all_have_def else "**否**（见下表缺项）。"),
        "",
        "| Service | 含 Controller | @OpenAPIDefinition |",
        "| --- | --- | --- |",
    ]
    def_lines += [
        f"| {s['service']} | 是 | {'是' if s['openapi_definition'] else '否'} |"
        for s in svc_with_ctrl
    ]
    return head + "\n\n".join(blocks) + "\n\n" + "\n".join(def_lines) + "\n"


def main():
    ap = argparse.ArgumentParser(description="从 Controller 源派生 API 端点清单")
    ap.add_argument("--check", action="store_true", help="仅校验，漂移则退出码 1")
    ap.add_argument("--out", default=str(DEFAULT_OUT), help="覆盖端点清单路径")
    ap.add_argument("--index", default=str(DEFAULT_INDEX), help="覆盖端点索引路径")
    args = ap.parse_args()

    out = Path(args.out)
    index = Path(args.index)
    text, endpoints, services = build()
    index_text = build_index_md(endpoints, services)

    if args.check:
        drift = []
        for p, want in ((out, text), (index, index_text)):
            if not p.exists():
                drift.append(f"MISSING {p}（未生成）")
            elif p.read_text(encoding="utf-8") != want:
                drift.append(f"DRIFT {p} 与 Controller 源不一致")
        if drift:
            for d in drift:
                print(f"[API_MANIFEST] {d}", file=sys.stderr)
            print("[API_MANIFEST] 运行 python3 scripts/gen_api_manifest.py 修正", file=sys.stderr)
            sys.exit(1)
        print(f"[API_MANIFEST] OK {len(endpoints)} 端点与源一致（清单 + 索引）")
        sys.exit(0)

    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(text, encoding="utf-8")
    index.parent.mkdir(parents=True, exist_ok=True)
    index.write_text(index_text, encoding="utf-8")
    print(f"[API_MANIFEST] WROTE {out} + {index}（{len(endpoints)} 端点）")


if __name__ == "__main__":
    main()

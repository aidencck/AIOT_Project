#!/usr/bin/env python3
"""AIoT API 契约清单生成器：从 Controller 源派生 API 端点清单（SSOT）。

职责：扫描 **/src/main/java/**/controller/*Controller.java，抽取类级 @RequestMapping
基础路径与方法级 @GetMapping/@PostMapping/@PutMapping/@DeleteMapping/@PatchMapping
（支持 @RequestMapping(method=...)、path/value 数组、{} 路径变量、类级无前缀），
派生出 **确定性** 端点清单 scripts/lib/api_endpoints.json（禁手改）。

端点字段：service(模块目录名) / controller(类名) / http_method / path(归一化，以 / 开头)
          / java_file(仓库相对路径) / line(方法级注解所在行)。

用法：
  python3 scripts/gen_api_manifest.py            # 生成/修正清单
  python3 scripts/gen_api_manifest.py --check    # 仅校验，漂移则退出码 1（CI 门禁）
  python3 scripts/gen_api_manifest.py --out <p>  # 覆盖输出路径
退出码：0=一致/已写入；1=--check 时存在漂移；2=参数错误
"""
import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_OUT = ROOT / "scripts" / "lib" / "api_endpoints.json"
CLASS_GLOB = "**/src/main/java/**/controller/*Controller.java"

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
                    })
    return endpoints


def build():
    files = sorted(ROOT.glob(CLASS_GLOB))
    endpoints = []
    for fp in files:
        endpoints.extend(parse_file(fp))
    endpoints.sort(key=lambda e: (e["service"], e["path"], e["http_method"], e["controller"], e["line"]))
    data = {
        "_comment": ("AIOT-GEN: api-endpoints（source: **/src/main/java/**/controller/*Controller.java）。"
                     "由 scripts/gen_api_manifest.py 生成，禁止手改。键序：service/path/http_method/controller/line。"),
        "count": len(endpoints),
        "endpoints": endpoints,
    }
    return json.dumps(data, ensure_ascii=False, indent=2) + "\n", endpoints


def main():
    ap = argparse.ArgumentParser(description="从 Controller 源派生 API 端点清单")
    ap.add_argument("--check", action="store_true", help="仅校验，漂移则退出码 1")
    ap.add_argument("--out", default=str(DEFAULT_OUT), help="覆盖输出路径")
    args = ap.parse_args()

    out = Path(args.out)
    text, endpoints = build()

    if args.check:
        if not out.exists():
            print(f"[API_MANIFEST] MISSING {out}（未生成）", file=sys.stderr)
            sys.exit(1)
        if out.read_text(encoding="utf-8") != text:
            print(f"[API_MANIFEST] DRIFT {out} 与 Controller 源不一致（运行 python3 scripts/gen_api_manifest.py 修正）",
                  file=sys.stderr)
            sys.exit(1)
        print(f"[API_MANIFEST] OK {len(endpoints)} 端点与源一致")
        sys.exit(0)

    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(text, encoding="utf-8")
    print(f"[API_MANIFEST] WROTE {out}（{len(endpoints)} 端点）")


if __name__ == "__main__":
    main()

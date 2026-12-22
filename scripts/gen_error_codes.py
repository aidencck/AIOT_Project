#!/usr/bin/env python3
"""AIoT 错误码目录生成器：从 ResultCode.java 源派生错误码目录（投影）。

职责：正则解析 aiot-common 模块的 ResultCode.java 枚举常量（NAME(code, "message")），
派生出**确定性**的 docs/api_error_codes.md 表格主体（禁手改）。文件的 frontmatter、
标题与说明块由本脚本**原样保留**——仅重写「表格头及之后」的表格区。

SSOT = ResultCode.java（枚举**声明顺序**即投影顺序，不做排序）。
类型判定：code < 1000 → 传输语义码；code ≥ 40000 → 业务域码；其余 → 未分配码（保留段）。
错误码域段规约见 docs/adr/0012-api-error-code-allocation.md。

用法：
  python3 scripts/gen_error_codes.py            # 生成/修正文档表格
  python3 scripts/gen_error_codes.py --check    # 仅校验，漂移/缺失则退出码 1（CI 门禁）
  python3 scripts/gen_error_codes.py --out <p>  # 覆盖输出路径
  python3 scripts/gen_error_codes.py --ssot <p> # 覆盖 SSOT 路径
退出码：0=一致/已写入；1=--check 时存在漂移或文档缺失；2=参数错误/SSOT 解析失败
"""
import argparse
import difflib
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_SSOT = ROOT / "aiot-common/src/main/java/com/aiot/common/api/ResultCode.java"
DEFAULT_DOC = ROOT / "docs/api_error_codes.md"

# 枚举常量行：NAME(123, "message")（允许任意缩进；message 支持转义）
ENTRY_RE = re.compile(r'^\s*([A-Z][A-Z0-9_]*)\s*\(\s*(\d+)\s*,\s*"((?:[^"\\]|\\.)*)"\s*\)')
TABLE_HEADER = "| code | 常量名 | 含义 | 类型 |"


def classify(code):
    """按域段规约判定错误码类型（与 ADR-0012 及 ResultCodeTest 一致）。"""
    if code < 1000:
        return "传输语义码"
    if code >= 40000:
        return "业务域码"
    return "未分配码"


def parse_result_code(ssot_path):
    """解析 ResultCode.java，按声明顺序返回 [(code, name, message), ...]。"""
    entries = []
    for line in ssot_path.read_text(encoding="utf-8").splitlines():
        m = ENTRY_RE.match(line)
        if m:
            entries.append((int(m.group(2)), m.group(1), m.group(3)))
    if not entries:
        print(f"[ERROR_CODE_GEN] ERROR 未能从 {ssot_path} 解析出任何枚举常量", file=sys.stderr)
        sys.exit(2)
    return entries


def build_table(entries):
    """生成 Markdown 表格主体（表头 + 分隔行 + 数据行）。"""
    lines = [TABLE_HEADER, "|---|---|---|---|"]
    for code, name, msg in entries:
        lines.append(f"| {code} | {name} | {msg} | {classify(code)} |")
    return "\n".join(lines) + "\n"


def split_head(doc_text):
    """返回 (head, found)：head=首个表格头之前的全部内容（frontmatter/标题/说明）。"""
    idx = doc_text.find(TABLE_HEADER)
    if idx == -1:
        return doc_text, False
    return doc_text[:idx], True


def render(entries, doc_text):
    """以现有文档的 head + 由 SSOT 派生的表格，渲染完整文档正文。"""
    head, found = split_head(doc_text)
    if not found:
        print(f"[ERROR_CODE_GEN] ERROR 文档缺少表格头「{TABLE_HEADER}」", file=sys.stderr)
        sys.exit(2)
    return head + build_table(entries)


def main():
    ap = argparse.ArgumentParser(description="从 ResultCode.java 派生错误码目录")
    ap.add_argument("--check", action="store_true", help="仅校验，漂移则退出码 1")
    ap.add_argument("--out", default=str(DEFAULT_DOC), help="覆盖输出路径")
    ap.add_argument("--ssot", default=str(DEFAULT_SSOT), help="覆盖 SSOT 路径")
    args = ap.parse_args()

    ssot = Path(args.ssot)
    out = Path(args.out)
    if not ssot.is_file():
        print(f"[ERROR_CODE_GEN] ERROR SSOT 缺失：{ssot}", file=sys.stderr)
        sys.exit(2)

    entries = parse_result_code(ssot)

    if args.check:
        if not out.exists():
            print(f"[ERROR_CODE_GEN] MISSING {out}（未生成）", file=sys.stderr)
            sys.exit(1)
        actual = out.read_text(encoding="utf-8")
        expected = render(entries, actual)
        if expected != actual:
            print(f"[ERROR_CODE_GEN] DRIFT {out} 与 {ssot} 不一致"
                  f"（运行 python3 scripts/gen_error_codes.py 修正）", file=sys.stderr)
            diff = "".join(difflib.unified_diff(
                actual.splitlines(keepends=True), expected.splitlines(keepends=True),
                fromfile=f"{out}（现状）", tofile=f"{out}（应由 ResultCode.java 派生）"))
            if diff:
                sys.stderr.write(diff if diff.endswith("\n") else diff + "\n")
            sys.exit(1)
        print(f"[ERROR_CODE_GEN] OK {len(entries)} 条错误码与源一致")
        sys.exit(0)

    if out.exists():
        rendered = render(entries, out.read_text(encoding="utf-8"))
    else:
        rendered = "# AIoT 统一错误码目录（ResultCode）\n\n" + build_table(entries)
    out.write_text(rendered, encoding="utf-8")
    print(f"[ERROR_CODE_GEN] WROTE {out}（{len(entries)} 条错误码）")


if __name__ == "__main__":
    main()

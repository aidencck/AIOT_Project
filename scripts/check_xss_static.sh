#!/usr/bin/env bash
# ======================================================================
# check_xss_static.sh — 静态管理页 XSS 门禁（innerHTML 未转义插值）
#
# 目的：把「AI 生成代码高频犯型——存储型 XSS（动态字段直插 innerHTML 未转义）」
#       （风险 S3，AI 生成 XSS 缺陷率约为人工 2.74×）从人工评审升级为**可判定谓词**：
#       凡 `innerHTML`/`outerHTML`/`insertAdjacentHTML` 赋值的模板字面量内，每个插值
#       `${expr}` 必须满足下列之一，否则判违规：
#         ① 以安全函数开头 ∈ gates.json → static_xss.safe_call_prefixes（如 escapeHtml/statusText）
#         ② 纯局部标识符（别名，正则 `^[A-Za-z_$][\w$]*$`，如 const id = escapeHtml(...)→${id}）
#         ③ 字面量三元（常量分支，如 item.exists ? "是" : "否"）
#         ④ 数值/空值守卫（如 x.count || 0）
#         ⑤ 内层模板字面量，其插值递归满足本谓词（如 ${list.map((x)=>\`<li>${escapeHtml(x)}</li>\`)}）
#
# 谓词：static_xss_unescaped（命中未转义插值数）= 0
# 判据：命中 → 打印「文件:行号 + 插值表达式 + 修复建议」，rc=1；无命中 → NO DRIFT，rc=0。
# 度量字段：static_xss_unescaped（期望 0）
# 失效判据（negative test）：--selftest 构造违规样例（${x.id} 直插）应 rc=1，
#   对照（${escapeHtml(x.id)}）应 rc=0，自证否证能力有效且不误伤已转义写法。
#
# 已知边界（诚实声明，非门禁缺陷）：本谓词按「表达式形态」判定，不做跨函数数据流分析；
#   若开发者把原始数据先赋给裸别名（const id = x.id）再插值，本门禁不报——该类须由
#   `aiot-security-audit` Skill / security-auditor Agent 人工复核。门禁治的是「直插」高频犯型。
#
# 口径 SSOT = .trae/governance/gates.json → static_xss 段（扫描 glob / sink / 安全前缀 /
#   安全形态正则 / 度量字段均从 SSOT 读取，脚本内不重复硬编码，防第二口径）。
# 用法：bash scripts/check_xss_static.sh [--selftest]
# 退出码：0=NO DRIFT；1=存在违规（或 selftest 失败）；2=SSOT/参数错误
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODE="scan"
for _a in "$@"; do
  case "$_a" in
    --selftest) MODE="selftest" ;;
    *) echo "未知参数: $_a（用法: bash scripts/check_xss_static.sh [--selftest]）" >&2; exit 2 ;;
  esac
done

# ---------- 核心扫描器：读取 SSOT，扫描目录或单文件 ----------
# 参数：$1=dirs|file  $2=单文件路径（mode=file 时）
run_scan() {
  python3 - "$ROOT" "$1" "${2:-}" <<'PY'
import json, re, sys
from pathlib import Path

root = Path(sys.argv[1]); mode = sys.argv[2]
target = sys.argv[3] if len(sys.argv) > 3 else ""

try:
    gates = json.loads((root / ".trae/governance/gates.json").read_text(encoding="utf-8"))
    cfg = gates["static_xss"]
except Exception as e:
    print(f"[ERROR] 读取 SSOT（gates.json → static_xss）失败：{e}", file=sys.stderr); sys.exit(2)

metric = cfg.get("metric_field", "static_xss_unescaped")
sinks = cfg.get("sink_tokens", ["innerHTML", "outerHTML"])
adjacent = cfg.get("insert_adjacent_tokens", ["insertAdjacentHTML"])
prefixes = cfg.get("safe_call_prefixes", [])
safe_forms = cfg.get("safe_interp_forms", [])
max_hits = int(cfg.get("max_violations", 0))

SINK = "|".join(re.escape(s) for s in sinks)
ADJ = "|".join(re.escape(s) for s in adjacent)
SINK_RE = re.compile(r"\.(?:" + SINK + r")\s*=\s*")
ADJ_RE = re.compile(r"\.(?:" + ADJ + r")\s*\(")


def line_of(text, idx):
    return text.count("\n", 0, idx) + 1


def skip_template(text, i):
    """text[i]=='`'：返回关闭反引号的下标（正确处理 ${} 与嵌套模板）。"""
    n = len(text); j = i + 1; stack = []
    while j < n:
        c = text[j]
        if c == "\\":
            j += 2; continue
        if c == "`":
            if stack and stack[-1] == "i":          # 插值内的嵌套模板
                j = skip_template(text, j) + 1; continue
            return j
        if not stack:
            if c == "$" and j + 1 < n and text[j + 1] == "{":
                stack.append("i"); j += 2; continue
        elif c == "{":
            stack.append("{")
        elif c == "}":
            stack.pop()
        j += 1
    return n - 1


def statement_end(text, start):
    """自 start 起到「括号深度 0 的分号」为止（跳过模板字面量），返回分号下标。"""
    depth = 0; i = start; n = len(text)
    while i < n:
        c = text[i]
        if c == "`":
            i = skip_template(text, i) + 1; continue
        if c in "([{":
            depth += 1
        elif c in ")]}":
            depth = max(0, depth - 1)
        elif c == ";" and depth == 0:
            return i
        i += 1
    return n


def balanced_end(text, open_idx):
    """自 '(' 起按括号配对找匹配 ')'（跳过模板字面量）。"""
    depth = 0; i = open_idx; n = len(text)
    while i < n:
        c = text[i]
        if c == "`":
            i = skip_template(text, i) + 1; continue
        if c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                return i
        i += 1
    return n


def expr_end(text, brace):
    """text[brace]=='{'：返回配对 '}' 的下标（跳过模板字面量）。"""
    depth = 0; i = brace; n = len(text)
    while i < n:
        c = text[i]
        if c == "\\":
            i += 2; continue
        if c == "`":
            i = skip_template(text, i) + 1; continue
        if c == "{":
            depth += 1
        elif c == "}":
            depth -= 1
            if depth == 0:
                return i
        i += 1
    return n - 1


def template_exprs(text, start, end):
    """模板字面量(下标 start..end)内所有顶层 ${...} 的表达式。"""
    out = []; i = start + 1
    while i < end:
        c = text[i]
        if c == "\\":
            i += 2; continue
        if c == "`":
            i = skip_template(text, i) + 1; continue
        if c == "$" and i + 1 < end and text[i + 1] == "{":
            j = expr_end(text, i + 1)
            out.append(text[i + 2:j]); i = j + 1; continue
        i += 1
    return out


def window_exprs(text, s, e):
    """窗口[s,e)内所有模板插值表达式 → [(expr, template_start)]（含嵌套模板内的）。"""
    out = []; i = s
    while i < e:
        if text[i] == "`":
            j = skip_template(text, i)
            out += [(x, i) for x in template_exprs(text, i, j)]
            i = j + 1
        else:
            i += 1
    return out


def expr_safe(expr):
    e = expr.strip()
    if not e:
        return True
    for pfx in prefixes:                                   # ① 安全函数调用
        if re.match(r"^" + re.escape(pfx) + r"\s*\(", e):
            return True
    for p in safe_forms:                                   # ②③④ 别名 / 字面量 / 三元 / 守卫
        if re.fullmatch(p, e):
            return True
    if "`" in e:                                           # ⑤ 内层模板：递归校验其全部插值
        ok = True; found = False; i = 0; n = len(e)
        while i < n:
            if e[i] == "`":
                j = skip_template(e, i); found = True
                for x in template_exprs(e, i, j):
                    if not expr_safe(x):
                        ok = False
                i = j + 1
            else:
                i += 1
        if found and ok:
            return True
    return False


def scan(path):
    hits = []
    try:
        text = path.read_text(encoding="utf-8", errors="ignore")
    except Exception:
        return hits
    windows = []
    for m in SINK_RE.finditer(text):
        windows.append((m.end(), statement_end(text, m.end())))
    for m in ADJ_RE.finditer(text):
        windows.append((m.end(), balanced_end(text, m.end() - 1)))
    for s, e in windows:
        for expr, off in window_exprs(text, s, e):
            if not expr_safe(expr):
                hits.append((path, line_of(text, off), expr.strip()))
    return hits


def relpath(p):
    try:
        return str(Path(p).resolve().relative_to(root.resolve()))
    except Exception:
        return str(p)


files = [Path(target)] if mode == "file" else sorted(root.glob(cfg["scan_glob"]))

violations = []
for f in files:
    violations += scan(f)

print("== 静态管理页 XSS 门禁（innerHTML 未转义插值）==")
print(f"  扫描: {cfg.get('scan_glob')} · sink={sinks + adjacent}")
print(f"  安全前缀: {prefixes}")
for f, line, expr in violations:
    print(f"  ✗ {relpath(f)}:{line}  插值 ${{{expr}}} 未转义 → 用 escapeHtml(...) 包裹")
print(f"  度量 {metric}={len(violations)}（上限 {max_hits}）")
ok = len(violations) <= max_hits
print(f"== 结果：{'NO DRIFT' if ok else 'XSS VIOLATION（%d 处）' % len(violations)} ==")
sys.exit(0 if ok else 1)
PY
}

# ---------- 自检（否证能力）----------
if [ "$MODE" = "selftest" ]; then
  TMP="$(mktemp -d)"
  trap 'rm -rf "$TMP"' EXIT
  cat > "$TMP/Violating.js" <<'JS'
function render(rows) {
  const root = document.getElementById("x");
  root.innerHTML = rows.map((r) => `<tr><td>${r.id}</td></tr>`).join("");
}
JS
  cat > "$TMP/Legal.js" <<'JS'
function render(rows) {
  const root = document.getElementById("x");
  root.innerHTML = rows.map((r) => `<tr><td>${escapeHtml(r.id)}</td></tr>`).join("");
}
JS
  echo "== XSS 门禁自检（否证能力）=="
  echo "  [否证] \${r.id} 直插（未转义）期望 rc=1"
  run_scan file "$TMP/Violating.js"; rc_bad=$?
  echo "  [对照] \${escapeHtml(r.id)} 期望 rc=0"
  run_scan file "$TMP/Legal.js"; rc_ok=$?
  if [ "$rc_bad" = 1 ] && [ "$rc_ok" = 0 ]; then
    echo "== 结果：SELFTEST PASSED（否证 rc=1，对照 rc=0，未误伤已转义写法）=="
    exit 0
  fi
  echo "== 结果：SELFTEST FAILED（否证 rc=$rc_bad 期望 1；对照 rc=$rc_ok 期望 0）=="
  exit 1
fi

# ---------- 默认：扫描源码目录 ----------
run_scan dirs
exit $?

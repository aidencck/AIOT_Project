#!/usr/bin/env bash
# ======================================================================
# check_key_semantics.sh — Redis 键语义门禁（全局唯一实体状态键误用租户感知 buildKey）
#
# 目的：把「全局唯一设备身份 / 影子实体的 Redis 状态键被误用租户感知 buildKey」这一缺陷
#       类别（失效模式 F1/F9，风险 R6/R7）从人工评审升级为**可判定谓词**：键若随租户上下文
#       加前缀，同一实体在「有 / 无租户上下文」两条路径下落到不同 Key，读写永不收敛——正是
#       影子收敛失败（shadow_converged_rate=0）与认证态分裂的根因。
#
# 谓词：在 scan_dirs（aiot-auth-service / aiot-device-service 的 src/main/java）内，
#       凡 `.buildKey(` 调用的实参命中下列实体标识之一，即判违规：
#         - entity_patterns 单值：shadow / revoked / credential-index
#         - entity_combos 组合：{auth,credential} / {device,status}
#       合法调用必须使用 buildGlobalKey（恒定全局格式，不随租户上下文变化）。
#
# 判据：命中 → 打印「文件:行号 + 建议改用 buildGlobalKey」，rc=1；
#       无命中 → 打印 NO DRIFT，rc=0。
# 度量字段：key_semantics_violations（期望 0）
# 失效判据（negative test）：--selftest 构造违规样例
#   `.buildKey("device", "shadow:reported", ...)` 与对照
#   `.buildGlobalKey("device", "shadow:reported", ...)`，断言前者 rc=1、后者 rc=0，
#   自证「否证能力有效」且「不误伤 buildGlobalKey（含 buildKey 子串）」。
#
# 口径 SSOT = .trae/governance/gates.json 的 key_semantics 段（扫描目录 / 实体标识模式 /
#   度量字段均从 SSOT 读取，脚本内不重复硬编码，防第二口径）。
# 用法：bash scripts/check_key_semantics.sh [--selftest]
# 退出码：0=NO DRIFT；1=存在违规（或 selftest 失败）；2=SSOT/参数错误
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODE="scan"
for _a in "$@"; do
  case "$_a" in
    --selftest) MODE="selftest" ;;
    *) echo "未知参数: $_a（用法: bash scripts/check_key_semantics.sh [--selftest]）" >&2; exit 2 ;;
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
    ks = gates["key_semantics"]
except Exception as e:
    print(f"[ERROR] 读取 SSOT（gates.json → key_semantics）失败：{e}", file=sys.stderr); sys.exit(2)

metric = ks.get("metric_field", "key_semantics_violations")
illegal_token = ks["illegal_call_token"]          # ".buildKey("（保证不匹配 ".buildGlobalKey("）
simple = ks.get("entity_patterns", [])
combos = ks.get("entity_combos", [])
illegal_re = re.compile(re.escape(illegal_token))


def strip_comments(text):
    """过滤注释行（// 整行、* / /* javadoc 行）与行尾 // 注释；保持行号对齐。"""
    out = []
    for ln in text.splitlines():
        s = ln.lstrip()
        if s.startswith("//") or s.startswith("*") or s.startswith("/*"):
            out.append("")
            continue
        if "//" in ln:
            ln = ln.split("//", 1)[0]
        out.append(ln)
    return "\n".join(out)


def extract_args(text, lparen):
    """从 '(' 起按括号配对截取实参串（支持跨行调用）。"""
    depth = 0
    for i in range(lparen, len(text)):
        c = text[i]
        if c == "(":
            depth += 1
        elif c == ")":
            depth -= 1
            if depth == 0:
                return text[lparen + 1:i]
    return text[lparen + 1:]


def violates(args):
    for p in simple:
        if p in args:
            return p
    for grp in combos:
        if all(t in args for t in grp):
            return "{" + "+".join(grp) + "}"
    return None


def scan(path):
    hits = []
    try:
        raw = path.read_text(encoding="utf-8", errors="ignore")
    except Exception:
        return hits
    text = strip_comments(raw)
    for m in illegal_re.finditer(text):
        args = extract_args(text, m.end() - 1)     # m.end()-1 = '(' 的下标
        hit = violates(args)
        if hit:
            line = text.count("\n", 0, m.start()) + 1
            hits.append((path, line, hit))
    return hits


def relpath(p):
    try:
        return str(Path(p).resolve().relative_to(root.resolve()))
    except Exception:
        return str(p)


files = []
if mode == "file":
    files = [Path(target)]
else:
    for d in ks.get("scan_dirs", []):
        files += sorted((root / d).rglob("*.java"))

violations = []
for f in files:
    violations += scan(f)

print("== Redis 键语义门禁（全局唯一实体状态键）==")
print(f"  扫描目录: {ks.get('scan_dirs', [])}")
print(f"  实体标识: 单值={simple} · 组合={combos}")
for f, line, hit in violations:
    print(f"  ✗ {relpath(f)}:{line}  命中实体标识 [{hit}] → 建议改用 buildGlobalKey")
print(f"  度量 {metric}={len(violations)}")
print(f"== 结果：{'NO DRIFT' if not violations else 'KEY SEMANTICS VIOLATION（%d 处）' % len(violations)} ==")
sys.exit(1 if violations else 0)
PY
}

# ---------- 自检（否证能力）----------
if [ "$MODE" = "selftest" ]; then
  TMP="$(mktemp -d)"
  trap 'rm -rf "$TMP"' EXIT
  cat > "$TMP/Violating.java" <<'JAVA'
class Violating {
    void m() {
        String k = redisUtils.buildKey("device", "shadow:reported", deviceId);
    }
}
JAVA
  cat > "$TMP/Legal.java" <<'JAVA'
class Legal {
    void m() {
        String k = redisUtils.buildGlobalKey("device", "shadow:reported", deviceId);
    }
}
JAVA
  echo "== 键语义门禁自检（否证能力）=="
  echo "  [否证] .buildKey(\"device\",\"shadow:reported\",...) 期望 rc=1"
  run_scan file "$TMP/Violating.java"; rc_bad=$?
  echo "  [对照] .buildGlobalKey(\"device\",\"shadow:reported\",...) 期望 rc=0"
  run_scan file "$TMP/Legal.java"; rc_ok=$?
  if [ "$rc_bad" = 1 ] && [ "$rc_ok" = 0 ]; then
    echo "== 结果：SELFTEST PASSED（否证 rc=1，对照 rc=0，未误伤 buildGlobalKey）=="
    exit 0
  fi
  echo "== 结果：SELFTEST FAILED（否证 rc=$rc_bad 期望 1；对照 rc=$rc_ok 期望 0）=="
  exit 1
fi

# ---------- 默认：扫描源码目录 ----------
run_scan dirs
exit $?

#!/usr/bin/env bash
# ======================================================================
# check_frontend_gate.sh — 前端门禁（aiot-admin-web / vitest）
#
# 目的：补齐「后端 101 测试 / 前端仅 4 文件」的测试证据不对称，
#       把前端单测从「可选」升级为「可机械阻断的门禁」，接入 pre-commit / CI。
#
# 行为：
#   - 无 aiot-admin-web 或 node_modules 缺失（CI 中由 npm ci 先装）→ skipped(0)
#   - 运行 vitest，任一失败 → failed(1)，阻断
# 用法：bash scripts/check_frontend_gate.sh [--json]
# 退出码：0=passed/skipped；1=failed
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
JSON=0
for a in "$@"; do [[ "$a" == "--json" ]] && JSON=1; done

python3 - "$ROOT" "$JSON" <<'PY'
import json, re, subprocess, sys
from pathlib import Path

root = Path(sys.argv[1]); as_json = sys.argv[2] == "1"
web = root / "aiot-admin-web"
ANSI = re.compile(r"\x1b\[[0-9;]*m")


def emit(status, reason, files=0, tests=0):
    rec = {"gate": "FRONTEND_GATE", "status": status, "reason": reason,
           "test_files": files, "tests": tests}
    if as_json:
        print(json.dumps(rec, ensure_ascii=False))
    else:
        print(f"[{status.upper()}] FRONTEND_GATE reason={reason} test_files={files} tests={tests}")
    return 0 if status in ("passed", "skipped") else 1


if not (web / "package.json").exists():
    sys.exit(emit("skipped", "no_frontend_module"))
if not (web / "node_modules").exists():
    # CI 中先 npm ci；本地未装依赖时跳过，不误判为失败
    sys.exit(emit("skipped", "node_modules_missing"))

proc = subprocess.run(["npm", "test", "--silent"], cwd=str(web),
                      capture_output=True, text=True)
text = ANSI.sub("", proc.stdout + proc.stderr)
mf = re.search(r"Test Files\s+(\d+)\s+passed", text)
mt = re.search(r"Tests\s+(\d+)\s+passed", text)
files = int(mf.group(1)) if mf else 0
tests = int(mt.group(1)) if mt else 0

if proc.returncode != 0:
    sys.exit(emit("failed", "vitest_failed", files, tests))
sys.exit(emit("passed", "ok", files, tests))
PY

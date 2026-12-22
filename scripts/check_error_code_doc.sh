#!/usr/bin/env bash
# ======================================================================
# check_error_code_doc.sh — 错误码目录↔代码漂移门禁（api_error_code）
#
# 目的：把「ResultCode.java = 错误码唯一事实源」升级为**可判定谓词**——以
#       scripts/gen_error_codes.py 从 ResultCode.java 派生的 docs/api_error_codes.md
#       表格为投影，比对文档现状；漂移即 RC=1，供 CI job `doc-code-drift-guard` 阻断。
#
# 口径 SSOT = .trae/governance/gates.json 的 drift.api_error_code 段（路径/度量字段单源，
# 脚本内不重复硬编码）。判据：投影表格必须与 ResultCode.java 枚举声明顺序逐行一致。
#
# 用法：bash scripts/check_error_code_doc.sh
# 退出码：0=无漂移；1=存在漂移/文档缺失；2=SSOT/参数错误
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
for _a in "$@"; do
  echo "未知参数: $_a（用法: bash scripts/check_error_code_doc.sh）" >&2; exit 2
done

python3 - "$ROOT" <<'PY'
import json, subprocess, sys
from pathlib import Path

root = Path(sys.argv[1])

# ---------- 读取 SSOT 配置（禁硬编码）----------
try:
    gates = json.loads((root / ".trae/governance/gates.json").read_text(encoding="utf-8"))
    cfg = gates["drift"]["api_error_code"]
except Exception as e:
    print(f"[ERROR_CODE_DRIFT] ERROR SSOT 读取失败（.trae/governance/gates.json → drift.api_error_code）：{e}", file=sys.stderr)
    sys.exit(2)

ssot_rel = cfg["ssot"]
doc_rel = cfg["doc"]
generator_rel = cfg["generator"]

print("== 错误码目录↔代码漂移门禁（api_error_code）==")
print(f"[ERROR_CODE_DRIFT] SSOT={ssot_rel} → 投影={doc_rel}（generator={generator_rel}）")

proc = subprocess.run(
    ["python3", generator_rel, "--check",
     "--ssot", str(root / ssot_rel), "--out", str(root / doc_rel)],
    cwd=str(root), capture_output=True, text=True)
rc = proc.returncode

msg = (proc.stdout or "") + (proc.stderr or "")
if msg.strip():
    sys.stdout.write(msg if msg.endswith("\n") else msg + "\n")
print(f"[ERROR_CODE_DRIFT] 结果：{'NO DRIFT' if rc == 0 else 'DRIFT DETECTED'}")
sys.exit(rc)
PY

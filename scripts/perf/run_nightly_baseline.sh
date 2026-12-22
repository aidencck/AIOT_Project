#!/usr/bin/env bash
# ======================================================================
# 稳定性能门禁一键复现：打负载 → 落盘报告 → assert_perf_gate 断言
# 口径 SSOT：profile 阈值 = scripts/perf/assert_perf_gate.py 的 THRESHOLDS（禁散落调参）
# 前置条件：
#   1) 目标 auth 服务已就绪（默认 http://127.0.0.1:8082）
#   2) 已导出 AIOT_EMQX_WEBHOOK_SECRET（与目标 auth 服务运行值一致，否则全 401）
# 用法：
#   AIOT_EMQX_WEBHOOK_SECRET=xxx \
#     bash scripts/perf/run_nightly_baseline.sh <profile> [total] [concurrency] [device_pool]
#   profile = nightly-baseline（默认，20000/200/5000）| ci-smoke
# 产物（稳定路径，供 A08 / CI artifact 引用）：
#   scripts/.release_state/perf/<profile>-<YYYYMMDD>.report.txt  原始 key=value 报告
#   scripts/.release_state/perf/<profile>-<YYYYMMDD>.json         机读断言 JSON（assert 输出）
# 退出码：沿用 assert_perf_gate.py 的 rc（0=passed / 1=failed / 2=用法或前置错误）
# ======================================================================
set -Eeuo pipefail

AIOT_ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"

PROFILE="${1:-nightly-baseline}"; shift || true
TOTAL="${1:-20000}"; shift || true
CONCURRENCY="${1:-200}"; shift || true
DEVICE_POOL="${1:-5000}"

BASE_URL="${PERF_BASE_URL:-http://127.0.0.1:8082}"

case "${PROFILE}" in
  ci-smoke|nightly-baseline) ;;
  *) echo "ERROR: unknown profile '${PROFILE}' (expect ci-smoke|nightly-baseline)" >&2; exit 2 ;;
esac

if [[ -z "${AIOT_EMQX_WEBHOOK_SECRET:-}" ]]; then
  echo "ERROR: AIOT_EMQX_WEBHOOK_SECRET is required (export it before running)." >&2
  echo "Usage: AIOT_EMQX_WEBHOOK_SECRET=xxx $0 <profile> [total] [concurrency] [device_pool]" >&2
  exit 2
fi

OUT_DIR="${AIOT_ROOT_DIR}/scripts/.release_state/perf"
mkdir -p "${OUT_DIR}"
STAMP="$(date -u +%Y%m%d)"
REPORT_FILE="${OUT_DIR}/${PROFILE}-${STAMP}.report.txt"
JSON_FILE="${OUT_DIR}/${PROFILE}-${STAMP}.json"

echo "[perf] profile=${PROFILE} base_url=${BASE_URL} total=${TOTAL} concurrency=${CONCURRENCY} device_pool=${DEVICE_POOL}"

# 1) 真实打负载：复用既有压测脚本（签名口径与 auth webhook 校验一致）
BASE_URL="${BASE_URL}" bash "${AIOT_ROOT_DIR}/scripts/perf_device_status_webhook.sh" \
  "${TOTAL}" "${CONCURRENCY}" "${DEVICE_POOL}" "${REPORT_FILE}"

# 2) 断言：stdout JSON 落盘为机读证据，rc 由 assert_perf_gate.py 决定
set +e
python3 "${AIOT_ROOT_DIR}/scripts/perf/assert_perf_gate.py" "${REPORT_FILE}" "${PROFILE}" | tee "${JSON_FILE}"
rc="${PIPESTATUS[0]}"
set -e

echo "[perf] report=${REPORT_FILE}"
echo "[perf] json=${JSON_FILE}"
echo "[perf] assert_rc=${rc}"
exit "${rc}"

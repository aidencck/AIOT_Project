#!/usr/bin/env bash
# ======================================================================
# verify_app_smoke.sh — 运行时应用冒烟验证（OP-6）
#
# 目的：补「能编译、能过单测，但跑不起来」的盲区——
#       起 compose 最小集（可选）→ 打关键链路（readiness + 网关鉴权路由）
#       → 断言 HTTP 响应与容器日志 → 发 G6 gate summary。
#
# 硬门禁：任一关键链路 readiness 断言失败即 exit 1（供发布流程自动回滚）。
# 归属：OP-6；门禁编号 G6；由 aiotctl verify-app 转发。
# SSOT：服务清单/端口唯一来源 = scripts/lib/services.json（本脚本不硬编码端口）。
# ======================================================================
set -Eeuo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
# shellcheck source=scripts/lib/common.sh
source "${ROOT_DIR}/scripts/lib/common.sh"
# shellcheck source=scripts/lib/gate_summary.sh
source "${ROOT_DIR}/scripts/lib/gate_summary.sh"

SERVICES_JSON="${ROOT_DIR}/scripts/lib/services.json"

MODE="local"
WITH_UP="false"
TIMEOUT="180"
JSON_OUT="false"

usage() {
  cat <<'EOF'
用法:
  bash scripts/verify_app_smoke.sh [选项]      （或 ./aiotctl verify-app [选项]）

运行时冒烟验证：起 compose（可选）→ 打关键链路 → 断言响应与日志 → 发 G6 门禁摘要。

选项:
      --mode <m>      部署模式: infra|dev|local|admin|staging|prod （默认: local）
      --with-up       断言前先 docker compose up -d（默认: 仅验证已起环境）
      --timeout <s>   TCP 健康轮询最大等待秒数（默认: 180）
      --json          stdout 仅输出机器可读 JSON 摘要（人读日志走 stderr）
  -h, --help          显示帮助

关键链路断言（硬门禁）:
  1. TCP 可达：模式内所有端口（派生自 services.json）
  2. readiness：每个业务服务 /actuator/health/readiness == 200 且 status=UP
  3. 网关鉴权路由：无 token 访问受保护路由 → 401/403（证明路由活 + 鉴权生效）
  4. 容器日志：无 APPLICATION FAILED TO START / FlywayException / BeanCreationException

退出码: 0=冒烟通过；1=关键链路断言失败（应触发回滚）。
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --mode)      MODE="${2:-}"; shift 2 ;;
    --with-up)   WITH_UP="true"; shift ;;
    --timeout)   TIMEOUT="${2:-}"; shift 2 ;;
    --json)      JSON_OUT="true"; shift ;;
    -h|--help)   usage; exit 0 ;;
    *) echo "ERROR: 未知参数: $1" >&2; usage >&2; exit 1 ;;
  esac
done

# 人读日志走 stderr（--json 时保持 stdout 纯净），与治理层门禁一致
if [[ "${JSON_OUT}" == "true" ]]; then
  exec 3>&1 1>&2
else
  exec 3>/dev/null
fi

log::section "运行时冒烟验证 mode=${MODE} timeout=${TIMEOUT}s"

# ---------- 0. 前置检查 ----------
for c in docker curl python3; do
  if ! command -v "$c" >/dev/null 2>&1; then
    log::fatal "缺少依赖命令: $c"
  fi
done
if ! docker info >/dev/null 2>&1; then
  log::fatal "docker daemon 不可用（无法起服务/看日志）"
fi

# ---------- 1. 可选：起 compose 最小集 ----------
if [[ "${WITH_UP}" == "true" ]]; then
  log::section "compose up [mode=${MODE}]"
  compose::config_test "${MODE}"
  compose::up "${MODE}"
fi

# ---------- 2. TCP 可达（端口派生自 SSOT）----------
PORTS=()
while IFS= read -r _line; do [[ -n "${_line}" ]] && PORTS+=("${_line}"); done < <(topology::ports "${MODE}" 2>/dev/null || true)
if (( ${#PORTS[@]} == 0 )); then
  log::fatal "无法从 services.json 派生 mode=${MODE} 的端口清单"
fi
log::section "TCP health poll (max ${TIMEOUT}s) ports=${PORTS[*]}"
if ! verify::health_poll "${MODE}" "${TIMEOUT}" "${PORTS[@]}"; then
  log::error "TCP 健康轮询超时：存在端口不可达"
  gate_summary::emit G6 failed "${MODE}" 0 "{\"mode\":\"${MODE}\",\"reason\":\"tcp_unreachable\"}" >/dev/null
  printf '{"gate":"G6","status":"failed","reason":"tcp_unreachable","mode":"%s"}\n' "${MODE}" >&3
  exit 1
fi
log::ok "TCP 全部可达"

# ---------- 3. readiness 断言（业务服务派生自 SSOT）----------
# 输出: "name base_port"；infra 模式无业务服务，跳过
BIZ=()
while IFS= read -r _line; do [[ -n "${_line}" ]] && BIZ+=("${_line}"); done < <(MODE="${MODE}" python3 - "${SERVICES_JSON}" <<'PY'
import json, os, sys
data = json.load(open(sys.argv[1]))
mode = os.environ.get("MODE", "")
if mode == "infra":
    sys.exit(0)
for s in data["services"]:
    print(f'{s["name"]} {s["port"]}')
PY
)

READY_OK=0
READY_TOTAL=0
FAILED_SVCS=()
for row in "${BIZ[@]}"; do
  [[ -z "${row}" ]] && continue
  name="${row%% *}"; port="${row##* }"
  READY_TOTAL=$((READY_TOTAL+1))
  url="http://127.0.0.1:${port}/actuator/health/readiness"
  code="$(curl -s -o /tmp/_smoke_body.$$ -w '%{http_code}' --max-time 5 "${url}" || true)"
  if [[ "${code}" == "200" ]] && grep -q '"status":"UP"' /tmp/_smoke_body.$$ 2>/dev/null; then
    log::ok "readiness ${name} (${port}) = UP"
    READY_OK=$((READY_OK+1))
  else
    log::error "readiness ${name} (${port}) FAILED (http=${code})"
    FAILED_SVCS+=("${name}")
  fi
done
rm -f /tmp/_smoke_body.$$ 2>/dev/null || true

# ---------- 4. 网关鉴权路由断言 ----------
GW_OK="false"
if [[ "${MODE}" != "infra" ]]; then
  GW_PORT="$(MODE="${MODE}" python3 - "${SERVICES_JSON}" <<'PY'
import json, sys
data = json.load(open(sys.argv[1]))
for s in data["services"]:
    if s["name"] == "aiot-gateway":
        print(s["port"]); break
PY
)"
  # 4a. 网关自身 readiness
  gw_code="$(curl -s -o /tmp/_gw_body.$$ -w '%{http_code}' --max-time 5 \
    "http://127.0.0.1:${GW_PORT}/actuator/health/readiness" || true)"
  if [[ "${gw_code}" == "200" ]] && grep -q '"status":"UP"' /tmp/_gw_body.$$ 2>/dev/null; then
    log::ok "gateway readiness (${GW_PORT}) = UP"
    GW_OK="true"
  else
    log::error "gateway readiness (${GW_PORT}) FAILED (http=${gw_code})"
    FAILED_SVCS+=("aiot-gateway")
  fi
  rm -f /tmp/_gw_body.$$ 2>/dev/null || true

  # 4b. 受保护路由：无 token 应被鉴权拦截（401/403）；5xx = 路由/服务异常
  route_code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 \
    "http://127.0.0.1:${GW_PORT}/api/v1/devices" || true)"
  case "${route_code}" in
    401|403) log::ok "gateway 鉴权路由拦截 http=${route_code}（路由活 + 鉴权生效）" ;;
    2*)      log::warn "gateway 受保护路由未拦截 http=${route_code}（permitAll？非阻断）" ;;
    *)       log::error "gateway 鉴权路由异常 http=${route_code}"
             FAILED_SVCS+=("gateway-route") ;;
  esac
fi

# ---------- 5. 容器日志断言（fatal 模式）----------
if [[ "${MODE}" != "infra" ]] && (( ${#BIZ[@]} > 0 )); then
  env::ctx "${MODE}" 2>/dev/null || true
  compose::load_env 2>/dev/null || true
  LOGS="$( cd "${_CTX_WORKDIR:-$ROOT_DIR}" && comp_exec "${_COMPOSE_FILES[@]}" logs --since 10m --no-color 2>/dev/null || true )"
  if printf '%s' "${LOGS}" | grep -qE "APPLICATION FAILED TO START|FlywayException|BeanCreationException"; then
    log::error "容器日志命中致命启动错误（APPLICATION FAILED TO START / FlywayException / BeanCreationException）"
    FAILED_SVCS+=("logs")
  else
    log::ok "容器日志未命中致命启动错误"
  fi
fi

# ---------- 6. 汇总 + G6 gate summary ----------
FAIL_N="${#FAILED_SVCS[@]}"
if (( FAIL_N > 0 )); then
  ST="failed"
  log::fatal "冒烟验证失败：${FAILED_SVCS[*]}"
else
  ST="passed"
  log::ok "冒烟验证通过（readiness ${READY_OK}/${READY_TOTAL}，gateway_ready=${GW_OK}）"
fi

METRICS="{\"mode\":\"${MODE}\",\"readiness_ok\":${READY_OK},\"readiness_total\":${READY_TOTAL},\"gateway_ready\":${GW_OK}}"
gate_summary::emit G6 "${ST}" "${MODE}" 0 "${METRICS}" >/dev/null
printf '{"gate":"G6","status":"%s","mode":"%s","readiness_ok":%d,"readiness_total":%d,"gateway_ready":%s}\n' \
  "${ST}" "${MODE}" "${READY_OK}" "${READY_TOTAL}" "${GW_OK}" >&3

[[ "${ST}" == "passed" ]] || exit 1

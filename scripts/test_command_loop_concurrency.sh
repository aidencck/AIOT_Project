#!/usr/bin/env bash
# ======================================================================
# test_command_loop_concurrency.sh
#   Implements [AC-4.3]：指令下发闭环「千级设备并发 E2E」压测（真实栈，禁止伪造数据）
#
# 目标：对 command-control-loop 能力（desired → downlink → ack → 影子收敛）给出
#       可复现、可机读的并发压测证据，产出 artifacts/command-loop/concurrency-report.json。
#
# 单台设备完整闭环：
#   1) POST /api/v1/devices/{deviceId}/shadow/desired          写入期望值 →
#   2) 服务端 SHADOW_COMMAND_DISPATCH → 消费落库 device_command 并发布 COMMAND_DISPATCH →
#   3) 从 Redis Stream 解析每台设备生成的 commandId →
#   4) 注入设备回执 COMMAND_ACK（reported=desired）→ 指令置 ACKED + reported 回写 →
#   5) GET /api/v1/devices/{deviceId}/shadow 断言 delta 收敛为 0 且 reported==desired。
#
# 判据（全满足 → status=passed / 退出码 0；否则 status=failed / 退出码 1）：
#   success_rate          >= MIN_SUCCESS_RATE         （desired 下发成功占比）
#   ack_rate              >= MIN_ACK_RATE             （成功解析 commandId 并回执占比）
#   shadow_converged_rate >= MIN_CONVERGED_RATE        （影子 delta 收敛占比）
#   p95_latency_ms        <= MAX_P95_LATENCY_MS
#
# 前置条件（任一缺失 → 打印 PRECHECK FAILED 并以退出码 2 中止；严禁用假数据“通过”）：
#   - 工具：curl / jq / python3 / docker
#   - 网关可达：GET ${BASE_GATEWAY}/actuator/health = 2xx
#   - docker 守护进程可用，且 Redis 容器（${REDIS_CONTAINER}）运行中
#
# 用法：
#   [COMMAND_LOOP_DEVICES=1000] [COMMAND_LOOP_CONCURRENCY=50] \
#   [BASE_GATEWAY=http://127.0.0.1:8080] bash scripts/test_command_loop_concurrency.sh
#   或：./aiotctl drill command-loop
# ======================================================================
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
# shellcheck source=lib/common.sh
source "${ROOT_DIR}/scripts/lib/common.sh"
secret::export_defaults

# ---------------- 参数（环境变量可覆盖）----------------
BASE_GATEWAY="${BASE_GATEWAY:-http://127.0.0.1:8080}"
DEVICES="${COMMAND_LOOP_DEVICES:-1000}"
CONCURRENCY="${COMMAND_LOOP_CONCURRENCY:-50}"
REDIS_CONTAINER="${REDIS_CONTAINER:-aiot-redis}"
STREAM_KEY="${COMMAND_LOOP_STREAM:-aiot:stream:device-event}"
ARTIFACT_DIR="${COMMAND_LOOP_ARTIFACT_DIR:-${ROOT_DIR}/artifacts/command-loop}"
REPORT_FILE="${COMMAND_LOOP_REPORT:-${ARTIFACT_DIR}/concurrency-report.json}"

MIN_SUCCESS_RATE="${COMMAND_LOOP_MIN_SUCCESS_RATE:-0.99}"
MIN_ACK_RATE="${COMMAND_LOOP_MIN_ACK_RATE:-0.99}"
MIN_CONVERGED_RATE="${COMMAND_LOOP_MIN_CONVERGED_RATE:-0.99}"
MAX_P95_LATENCY_MS="${COMMAND_LOOP_MAX_P95_LATENCY_MS:-5000}"

ADMIN_PHONE="${AIOT_PLATFORM_ADMIN_PHONE:-13900000000}"
PASSWORD="${COMMAND_LOOP_PASSWORD:-Aa123456!}"
# desired 下发时等待 COMMAND_DISPATCH 事件落盘的轮询上限
DOWNLINK_WAIT_ATTEMPTS="${COMMAND_LOOP_DOWNLINK_WAIT_ATTEMPTS:-60}"
DOWNLINK_WAIT_INTERVAL="${COMMAND_LOOP_DOWNLINK_WAIT_INTERVAL:-2}"
# 回执后等待影子收敛的轮询上限
CONVERGE_WAIT_ATTEMPTS="${COMMAND_LOOP_CONVERGE_WAIT_ATTEMPTS:-30}"
CONVERGE_WAIT_INTERVAL="${COMMAND_LOOP_CONVERGE_WAIT_INTERVAL:-2}"

log() { printf '\n[%s] %s\n' "$(date '+%H:%M:%S')" "$*"; }
fail_precheck() {
  echo "PRECHECK FAILED: $*" >&2
  echo "本脚本要求真实可用的运行栈，缺失前置条件即中止，不以任何模拟/假数据代替。" >&2
  exit 2
}

# ---------------- 前置条件自检（缺失即退出非 0，不伪造数据）----------------
for cmd in curl jq python3 docker; do
  command -v "${cmd}" >/dev/null 2>&1 || fail_precheck "缺少命令：${cmd}"
done

GW_CODE="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 "${BASE_GATEWAY}/actuator/health" 2>/dev/null || true)"
[[ -n "${GW_CODE}" ]] || GW_CODE="000"
if [[ ! "${GW_CODE}" =~ ^2 ]]; then
  fail_precheck "网关不可达：GET ${BASE_GATEWAY}/actuator/health → ${GW_CODE}（请先 ./aiotctl dev up 或 ./aiotctl local up）"
fi

docker info >/dev/null 2>&1 || fail_precheck "docker 守护进程不可用（请启动 Docker Desktop）"
if ! docker ps --format '{{.Names}}' 2>/dev/null | grep -qx "${REDIS_CONTAINER}"; then
  fail_precheck "Redis 容器 ${REDIS_CONTAINER} 未运行（Stream 注入回执依赖它）"
fi

mkdir -p "${ARTIFACT_DIR}"
WORK_DIR="$(mktemp -d)"

STAMP="$(date +%s)"
OWNER_PHONE="13977${STAMP: -6}"
HOME_NAME="CmdLoopHome-${STAMP}"
PRODUCT_NAME="CmdLoopProduct-${STAMP}"
THING_MODEL='{"schema":"aiot.device-model/v1","properties":[{"identifier":"power","name":"Power","dataType":{"type":"bool"}}]}'
DESIRED_BODY='{"power":1}'
REPORTED_BODY='{"power":1}'

DEV_REGISTRY="${WORK_DIR}/devices.txt"        # "legacyDeviceId globalDeviceId" 每行一台
DESIRED_RESULTS="${WORK_DIR}/desired.txt"      # "httpCode timeTotalSeconds" 每行一次下发
MAPPING_FILE="${WORK_DIR}/mapping.txt"         # "globalDeviceId commandId" 每行一条下行指令
CONVERGED_FILE="${WORK_DIR}/converged.txt"     # 每行 1=收敛 / 0=未收敛
: > "${DEV_REGISTRY}"; : > "${DESIRED_RESULTS}"; : > "${MAPPING_FILE}"; : > "${CONVERGED_FILE}"

cleanup() { rm -rf "${WORK_DIR}"; }
trap cleanup EXIT

api_gateway() {
  local method="$1" path="$2" token="${3:-}" data="${4:-}"
  local args=(-sS -X "${method}" "${BASE_GATEWAY}${path}" -H "Content-Type: application/json")
  [[ -n "${token}" ]] && args+=(-H "Authorization: Bearer ${token}")
  [[ -n "${data}" ]] && args+=(-d "${data}")
  curl "${args[@]}"
}

# ---------------- Stream 读取辅助（须在 step 4 使用前定义，否则调用即 command-not-found）----------------
stream_len() {
  docker exec "${REDIS_CONTAINER}" redis-cli XLEN "${STREAM_KEY}" | tr -d '\r'
}

last_stream_id() {
  # 取 stream 当前最后一条 entry 的 id，作为「下发前水位」基准；
  # 相比 XLEN 差分，用 id 开区间可精确只读新增条目，避免被历史事件污染（实测污染会导致映射错乱）。
  docker exec "${REDIS_CONTAINER}" redis-cli --raw XREVRANGE "${STREAM_KEY}" + - COUNT 1 | head -1 | tr -d '\r'
}

read_entries_since() {
  # 读取严格晚于基准 id 的全部条目（XRANGE 的 '(' 表示开区间）。
  local since="$1"
  if [[ -z "${since}" ]]; then
    docker exec "${REDIS_CONTAINER}" redis-cli --raw XRANGE "${STREAM_KEY}" - +
  else
    docker exec "${REDIS_CONTAINER}" redis-cli --raw XRANGE "${STREAM_KEY}" "(${since}" +
  fi
}

# 解析 redis-cli XRANGE --raw 输出：按 entry 归并 field/value，取 eventType=COMMAND_DISPATCH。
parse_command_dispatch() {
  # stdin 承载 redis 原始条目（来自管道），故 python 程序必须经 -c 传入；
  # 若写成 "python3 - <<PY" 形式，管道会覆盖 heredoc 成为程序源，导致 SyntaxError 且解析恒空。
  python3 -c "$(cat <<'PY'
import json, re, sys
lines = sys.stdin.read().splitlines()
rid = re.compile(r'^\d+-\d+$')
entries, cur = [], None
i = 0
while i < len(lines):
    if rid.match(lines[i]):
        cur = {}
        entries.append(cur)
        i += 1
        continue
    if cur is not None and i + 1 < len(lines):
        cur[lines[i]] = lines[i + 1]
        i += 2
    else:
        i += 1
for e in entries:
    if e.get('eventType') != 'COMMAND_DISPATCH':
        continue
    payload = e.get('payload')
    if not payload:
        continue
    try:
        ev = json.loads(payload)
    except Exception:
        continue
    body = ev.get('payload') or {}
    cmd = body.get('commandId')
    dev = ev.get('deviceId') or e.get('deviceId')
    if cmd and dev:
        print(f"{dev} {cmd}")
PY
)"
}

# ---------------- 1. 账号与租户/产品准备 ----------------
log "1 注册并登录 owner / platform admin"
OWNER_REG_BODY="$(jq -nc --arg phone "${OWNER_PHONE}" --arg password "${PASSWORD}" --arg nickname "owner-${STAMP}" '{phone:$phone,password:$password,nickname:$nickname}')"
api_gateway POST /api/v1/users/register "" "${OWNER_REG_BODY}" >/dev/null || true
OWNER_LOGIN="$(api_gateway POST /api/v1/users/login "" "$(jq -nc --arg phone "${OWNER_PHONE}" --arg password "${PASSWORD}" '{phone:$phone,password:$password}')")"
OWNER_TOKEN="$(printf '%s' "${OWNER_LOGIN}" | jq -r '.data.token // empty')"
[[ -n "${OWNER_TOKEN}" ]] || fail_precheck "owner 登录失败：${OWNER_LOGIN}"

ADMIN_REG_BODY="$(jq -nc --arg phone "${ADMIN_PHONE}" --arg password "${PASSWORD}" --arg nickname "admin-${STAMP}" '{phone:$phone,password:$password,nickname:$nickname}')"
api_gateway POST /api/v1/users/register "" "${ADMIN_REG_BODY}" >/dev/null || true
ADMIN_LOGIN="$(api_gateway POST /api/v1/users/login "" "$(jq -nc --arg phone "${ADMIN_PHONE}" --arg password "${PASSWORD}" '{phone:$phone,password:$password}')")"
ADMIN_TOKEN="$(printf '%s' "${ADMIN_LOGIN}" | jq -r '.data.token // empty')"
[[ -n "${ADMIN_TOKEN}" ]] || fail_precheck "platform admin 登录失败：${ADMIN_LOGIN}"

log "2 创建家庭与产品"
HOME_RESP="$(api_gateway POST /api/v1/homes "${OWNER_TOKEN}" "$(jq -nc --arg name "${HOME_NAME}" '{name:$name,location:"CmdLoop Lab"}')")"
HOME_ID="$(printf '%s' "${HOME_RESP}" | jq -r '.data // empty')"
[[ -n "${HOME_ID}" && "${HOME_ID}" != "null" ]] || fail_precheck "创建家庭失败：${HOME_RESP}"

PRODUCT_RESP="$(api_gateway POST /api/v1/products "${ADMIN_TOKEN}" "$(jq -nc --arg name "${PRODUCT_NAME}" --arg tm "${THING_MODEL}" '{name:$name,description:"command loop concurrency",nodeType:1,thingModelJson:$tm}')")"
PRODUCT_KEY="$(printf '%s' "${PRODUCT_RESP}" | jq -r '.data // empty')"
[[ -n "${PRODUCT_KEY}" && "${PRODUCT_KEY}" != "null" ]] || fail_precheck "创建产品失败：${PRODUCT_RESP}"

# ---------------- 2. 并发批量创建 N 台设备 ----------------
create_one_device() {
  # Implements [AC-4.3]：并发配网单台设备，成功即登记 legacy↔global 编号
  local i="$1" name resp code legacy global
  name="cmdloop-${STAMP}-${i}"
  resp="$(curl -sS -X POST "${BASE_GATEWAY}/api/v1/devices" \
      -H "Content-Type: application/json" -H "Authorization: Bearer ${OWNER_TOKEN}" \
      -d "$(jq -nc --arg deviceName "$name" --arg productKey "$PRODUCT_KEY" --arg homeId "$HOME_ID" \
        '{deviceName:$deviceName,productKey:$productKey,homeId:$homeId}')" || echo '{}')"
  code="$(printf '%s' "$resp" | jq -r '.code // empty' 2>/dev/null)"
  if [[ "$code" == "200" ]]; then
    legacy="$(printf '%s' "$resp" | jq -r '.data.deviceId // empty' 2>/dev/null)"
    global="$(printf '%s' "$resp" | jq -r '.data.globalDeviceId // empty' 2>/dev/null)"
    if [[ -n "$legacy" && "$legacy" != "null" && -n "$global" && "$global" != "null" ]]; then
      printf '%s %s\n' "$legacy" "$global" >> "${DEV_REGISTRY}"
    fi
  fi
}

log "3 并发创建设备（${DEVICES} 台，并发度 ${CONCURRENCY}）"
export BASE_GATEWAY OWNER_TOKEN PRODUCT_KEY HOME_ID STAMP DEV_REGISTRY
export -f create_one_device
seq 1 "${DEVICES}" | xargs -n1 -P "${CONCURRENCY}" bash -c 'create_one_device "$@"' _
CREATED="$(wc -l < "${DEV_REGISTRY}" | tr -d ' ')"
log "   设备创建成功 ${CREATED}/${DEVICES}"
(( CREATED > 0 )) || fail_precheck "无设备创建成功，压测无法继续"

# ---------------- 3. 并发下发 desired（记录延迟）----------------
desired_one() {
  # Implements [AC-4.3]：并发写入期望值，记录 HTTP 码与耗时（秒）
  local legacy="$1" out
  out="$(curl -sS -o /dev/null -w '%{http_code} %{time_total}' -X POST \
      "${BASE_GATEWAY}/api/v1/devices/${legacy}/shadow/desired" \
      -H "Content-Type: application/json" -H "Authorization: Bearer ${OWNER_TOKEN}" \
      -d "${DESIRED_BODY}" || echo '000 0')"
  printf '%s\n' "$out" >> "${DESIRED_RESULTS}"
}

# 在触发下发前采集 stream 水位（最后一条 entry 的 id）：desired 会经「影子下行事件→COMMAND_DISPATCH」
# 几乎同步产生新条目，用 id 开区间精确锁定「本批次新增」条目，避免历史事件污染（实测污染会导致映射错乱）。
BASE_ID="$(last_stream_id 2>/dev/null || true)"

log "4 并发下发 desired"
export DESIRED_BODY DESIRED_RESULTS
export -f desired_one
awk '{print $1}' "${DEV_REGISTRY}" | xargs -n1 -P "${CONCURRENCY}" bash -c 'desired_one "$@"' _
DESIRED_OK="$(awk '$1 ~ /^2/ {c++} END {print c+0}' "${DESIRED_RESULTS}")"
log "   desired 成功 ${DESIRED_OK}/${CREATED}"

log "5 等待并解析本批次下行指令（COMMAND_DISPATCH）"
# 仅解析「下发前水位之后新增」且「属于本批次设备」的 COMMAND_DISPATCH：
# 前者用 stream id 开区间锁定，后者用本批次 globalDeviceId 白名单过滤，双重隔离历史事件干扰。
: > "${MAPPING_FILE}"
GLOBAL_IDS_FILE="${WORK_DIR}/global_ids.txt"
awk '{print $2}' "${DEV_REGISTRY}" | sort -u > "${GLOBAL_IDS_FILE}"
for (( attempt=1; attempt<=DOWNLINK_WAIT_ATTEMPTS; attempt++ )); do
  read_entries_since "${BASE_ID}" | parse_command_dispatch 2>/dev/null \
    | awk 'NR==FNR{ids[$1]=1; next} ($1 in ids) && !seen[$1]++ {print}' \
        "${GLOBAL_IDS_FILE}" - > "${MAPPING_FILE}" || true
  RESOLVED="$(wc -l < "${MAPPING_FILE}" | tr -d ' ')"
  if (( RESOLVED >= DESIRED_OK && DESIRED_OK > 0 )); then
    break
  fi
  sleep "${DOWNLINK_WAIT_INTERVAL}"
done
RESOLVED="$(wc -l < "${MAPPING_FILE}" | tr -d ' ')"
log "   解析到下行指令 ${RESOLVED}/${DESIRED_OK}"

# ---------------- 5. 并发注入设备回执 COMMAND_ACK ----------------
ack_one() {
  # Implements [AC-4.3]：以真实事件格式注入设备回执，reported=desired
  local global_id="$1" command_id="$2" payload
  payload="$(jq -nc --arg et "COMMAND_ACK" --arg dev "$global_id" --arg cid "$command_id" --argjson rep "${REPORTED_BODY}" \
    '{eventId:("ack-"+(now|tostring)), eventType:$et, deviceId:$dev, timestamp:((now*1000)|floor), source:"concurrency-harness", version:1, payload:{commandId:$cid, status:"SUCCESS", reported:$rep}}')"
  docker exec "${REDIS_CONTAINER}" redis-cli XADD "${STREAM_KEY}" '*' payload "$payload" >/dev/null
}

log "6 并发注入 COMMAND_ACK 回执"
export REDIS_CONTAINER STREAM_KEY REPORTED_BODY
export -f ack_one
if (( RESOLVED > 0 )); then
  xargs -n2 -P "${CONCURRENCY}" bash -c 'ack_one "$@"' _ < "${MAPPING_FILE}"
fi
ACKS_INJECTED="${RESOLVED}"

# ---------------- 6. 并发校验影子收敛 ----------------
converge_one() {
  # Implements [AC-4.3]：desired/reported 收敛断言（delta 为空且 reported.power==1）
  local legacy="$1" resp delta_len power
  resp="$(curl -sS "${BASE_GATEWAY}/api/v1/devices/${legacy}/shadow" \
      -H "Authorization: Bearer ${OWNER_TOKEN}" || echo '{}')"
  delta_len="$(printf '%s' "$resp" | jq -r '.data.delta | length' 2>/dev/null || echo -1)"
  power="$(printf '%s' "$resp" | jq -r '.data.reported.power // empty' 2>/dev/null)"
  if [[ "$delta_len" == "0" && "$power" == "1" ]]; then
    echo 1 >> "${CONVERGED_FILE}"
  else
    echo 0 >> "${CONVERGED_FILE}"
  fi
}

log "7 校验影子收敛"
export CONVERGED_FILE
export -f converge_one
# 给回执处理留出收敛窗口，轮询直到收敛数达标或超时
for (( attempt=1; attempt<=CONVERGE_WAIT_ATTEMPTS; attempt++ )); do
  : > "${CONVERGED_FILE}"
  awk '{print $1}' "${DEV_REGISTRY}" | xargs -n1 -P "${CONCURRENCY}" bash -c 'converge_one "$@"' _
  CONVERGED="$(awk '$1==1 {c++} END {print c+0}' "${CONVERGED_FILE}")"
  if (( CONVERGED >= CREATED )); then
    break
  fi
  sleep "${CONVERGE_WAIT_INTERVAL}"
done
CONVERGED="$(awk '$1==1 {c++} END {print c+0}' "${CONVERGED_FILE}")"
log "   影子收敛 ${CONVERGED}/${CREATED}"

# ---------------- 7. 汇总度量 ----------------
awk '{print $2}' "${DESIRED_RESULTS}" | sort -n > "${WORK_DIR}/lat_sorted.txt"
P95_MS="$(awk -v p=95 '{a[NR]=$1} END{if(NR==0){print "0"; exit} rank=int((p/100)*(NR-1))+1; if(rank<1)rank=1; if(rank>NR)rank=NR; printf "%.3f", a[rank]*1000}' "${WORK_DIR}/lat_sorted.txt")"
NET_FAIL="$(awk '$1 == "000" {c++} END {print c+0}' "${DESIRED_RESULTS}")"
HTTP_5XX="$(awk '$1 ~ /^5/ {c++} END {print c+0}' "${DESIRED_RESULTS}")"

if (( CREATED > 0 )); then
  SUCCESS_RATE="$(awk -v a="${DESIRED_OK}" -v b="${CREATED}" 'BEGIN{printf "%.4f", a/b}')"
  CONVERGED_RATE="$(awk -v a="${CONVERGED}" -v b="${CREATED}" 'BEGIN{printf "%.4f", a/b}')"
else
  SUCCESS_RATE="0"; CONVERGED_RATE="0"
fi
if (( DESIRED_OK > 0 )); then
  ACK_RATE="$(awk -v a="${RESOLVED}" -v b="${DESIRED_OK}" 'BEGIN{r=a/b; if(r>1)r=1; printf "%.4f", r}')"
else
  ACK_RATE="0"
fi

STATUS="passed"
awk -v v="${SUCCESS_RATE}" -v t="${MIN_SUCCESS_RATE}" 'BEGIN{exit !(v+0>=t+0)}' || STATUS="failed"
awk -v v="${ACK_RATE}" -v t="${MIN_ACK_RATE}" 'BEGIN{exit !(v+0>=t+0)}' || STATUS="failed"
awk -v v="${CONVERGED_RATE}" -v t="${MIN_CONVERGED_RATE}" 'BEGIN{exit !(v+0>=t+0)}' || STATUS="failed"
awk -v v="${P95_MS}" -v t="${MAX_P95_LATENCY_MS}" 'BEGIN{exit !(v+0<=t+0)}' || STATUS="failed"

jq -nc \
  --argjson devices "${DEVICES}" \
  --argjson devices_created "${CREATED}" \
  --argjson desired_dispatched "${DESIRED_OK}" \
  --argjson commands_downlinked "${RESOLVED}" \
  --argjson acks_injected "${ACKS_INJECTED}" \
  --argjson shadow_converged "${CONVERGED}" \
  --argjson network_failed "${NET_FAIL}" \
  --argjson http_5xx "${HTTP_5XX}" \
  --argjson success_rate "${SUCCESS_RATE}" \
  --argjson ack_rate "${ACK_RATE}" \
  --argjson shadow_converged_rate "${CONVERGED_RATE}" \
  --argjson p95_latency_ms "${P95_MS}" \
  --argjson concurrency "${CONCURRENCY}" \
  --arg gateway "${BASE_GATEWAY}" \
  --arg stream "${STREAM_KEY}" \
  --arg status "${STATUS}" \
  --arg timestamp "$(date -u +%Y-%m-%dT%H:%M:%SZ)" \
  '{devices:$devices, devices_created:$devices_created, concurrency:$concurrency,
    desired_dispatched:$desired_dispatched, commands_downlinked:$commands_downlinked,
    acks_injected:$acks_injected, shadow_converged:$shadow_converged,
    network_failed:$network_failed, http_5xx:$http_5xx,
    success_rate:$success_rate, ack_rate:$ack_rate, shadow_converged_rate:$shadow_converged_rate,
    p95_latency_ms:$p95_latency_ms, gateway:$gateway, stream:$stream,
    status:$status, timestamp:$timestamp}' | tee "${REPORT_FILE}"

echo
echo "报告已写入：${REPORT_FILE}"
if [[ "${STATUS}" == "passed" ]]; then
  echo "COMMAND LOOP CONCURRENCY PASSED"
  exit 0
else
  echo "COMMAND LOOP CONCURRENCY FAILED（未达判据，详见报告）" >&2
  exit 1
fi

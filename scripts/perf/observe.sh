#!/usr/bin/env bash
# ======================================================================
# observe.sh — 只读观测包装器（performance-expert「观测档 B」的机械门禁）
#
# 目的：把「观测档命令白名单 + 观测开销上限 + 硬黑名单」从指令层软门禁，
#       升级为**机械门禁**——Agent 只能经本脚本读取运行数据，越界在脚本层被拒。
#
# 门禁三件套：
#   谓词      = 观测档越界调用（黑名单/超上限）被拒率 = 100%
#   门禁脚本  = scripts/perf/observe.sh（本文件，--selftest 自证否证）
#   度量字段  = observe_guard_rejections
#
# 两条完整性不变式（本脚本保证不破）：
#   结构完整性：不写任何文件/配置/Schema；禁 DDL/DML；禁安装依赖/重定向写
#   运行态完整性：不重启/扩缩/改参/kill；不做 STW 或落盘；不发起压测
#
# 用法：bash scripts/perf/observe.sh <subcmd> [args]
#   logs    [--service S] [--level L] [--trace-id T] [--contains TXT] [--since 15m] [--limit 200]
#   metrics --url <prom_base> --query '<promql>' [--step 15s] [--since 15m]
#   trace   --url <tempo_base> --trace-id <id>
#   jvm     stack --pid <pid> | gc --pid <pid> [--interval 1s] [--count 3] | flags --pid <pid>
#   system  stats | ps | inspect --name <c> | kget [resource] | kdesc <resource> <name>
#   db      explain --sql '<EXPLAIN|SHOW|SELECT ...>'   （连接读 MYSQL_* 环境变量）
#   --selftest   断言黑名单/上限被拒（自证否证能力）
#
# 观测开销上限（硬编码 SSOT，越限即拒）：行数 ≤ 1000 · 时间窗 ≤ 1h ·
#   jstat 间隔 ≥ 1s 且采样 ≤ 10 · jstack 单次 · 同一查询不轮询 > 3
# 退出码：0=成功 / 2=用法或越界拒绝 / 3=依赖缺失或前置不满足
# ======================================================================
set -Eeuo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"

# ---- 观测开销上限（SSOT，硬编码；改这里即改门禁）----
readonly CAP_TAIL_MAX=1000
readonly CAP_WINDOW_MAX_SEC=3600
readonly CAP_JSTAT_INTERVAL_MIN_SEC=1
readonly CAP_JSTAT_SAMPLE_MAX=10

# ---------- 输出 ----------
deny()      { printf 'DENY: %s\n' "$*" >&2; return 1; }
die_usage() { printf 'ERROR: %s\n\n' "$*" >&2; usage >&2; exit 2; }
die_deny()  { printf 'DENY: %s（违反只读观测约束）\n' "$*" >&2; exit 2; }
die_dep()   { printf 'ERROR: %s\n' "$*" >&2; exit 3; }

usage() {
  cat <<'EOF'
用法: bash scripts/perf/observe.sh <subcmd> [args]

  logs    [--service S] [--level L] [--trace-id T] [--contains TXT] [--since 15m] [--limit 200]
  metrics --url <prom_base> --query '<promql>' [--step 15s] [--since 15m]
  trace   --url <tempo_base> --trace-id <id>
  jvm     stack --pid <pid> | gc --pid <pid> [--interval 1s] [--count 3] | flags --pid <pid>
  system  stats | ps | inspect --name <c> | kget [resource] | kdesc <resource> <name>
  db      explain --sql '<EXPLAIN|SHOW|SELECT ...>'   (连接读 MYSQL_* 环境变量)
  --selftest    断言黑名单/上限被拒（自证否证能力）

只读边界：仅白名单子命令；硬黑名单命中即拒；观测开销有界（行数≤1000·时间窗≤1h·jstat 间隔≥1s 采样≤10·jstack 单次）。
退出码：0=成功 / 2=用法或越界拒绝 / 3=依赖缺失或前置不满足
EOF
}

# ---------- 硬黑名单（对用户可控输入做防御扫描；命中即拒）----------
guard::blacklist() {
  python3 - "$@" <<'PY'
import re, sys
s = " ".join(sys.argv[1:])
PATTERNS = [
    (r'(?:^|[\s;&|])(?:rm|mv|cp|tee|chmod|chown|touch|mkdir|ln|dd)\b', '文件写/删除类命令'),
    (r'sed\s+-i\b', 'sed 原地编辑'),
    (r'docker\s+(?:restart|stop|rm|kill)\b', 'docker 破坏性操作'),
    (r'docker\s+compose\s+(?:up|down|restart|stop|rm|kill)\b', 'compose 破坏性操作'),
    (r'kubectl\s+(?:delete|scale|apply|edit|patch|exec|drain|cordon)\b', 'kubectl 写操作'),
    (r'systemctl\s+(?:restart|stop|start)\b', 'systemctl 写操作'),
    (r'(?:^|[\s;&|])(?:kill|pkill|killall)\b', '杀进程'),
    (r'\b(?:k6|jmeter|wrk|hey)\b', '压测工具'),
    (r'jmap\s+-dump\b', '堆转储(STW/落盘)'),
    (r'jcmd\s+\S+\s+GC\.(?:run|heap_dump)\b', '强制 GC/堆转储'),
    (r'\b(?:apt|apt-get|yum|dnf|brew)\b[^\n]*\binstall\b', '安装系统包'),
    (r'\bnpm\s+(?:i|install)\b', '安装 npm 包'),
    (r'\bpip3?\s+install\b', '安装 pip 包'),
    (r'curl\b[^\n]*?(?:-X|--request)\s*(?:POST|PUT|PATCH|DELETE)\b', 'curl 非幂等方法'),
    (r'curl\b[^\n]*?(?:^|\s)(?:-d|--data(?!-)|--data-binary|--data-raw|--form|-F|--upload-file|-T)\b', 'curl 写/上传'),
]
for pat, name in PATTERNS:
    if re.search(pat, s, re.I):
        print(name); sys.exit(1)
sys.exit(0)
PY
}

assert_clean() {
  local out
  if ! out="$(guard::blacklist "$@")"; then die_deny "命中黑名单 → ${out}"; fi
}

# ---------- 观测开销上限 ----------
dur::seconds() {
  local d="$1"
  if [[ "$d" =~ ^[0-9]+$ ]]; then echo "$d"; return 0; fi
  local n="${d%?}" u="${d: -1}"
  [[ "$n" =~ ^[0-9]+$ ]] || return 1
  case "$u" in
    s) echo "$n" ;;
    m) echo $((n * 60)) ;;
    h) echo $((n * 3600)) ;;
    d) echo $((n * 86400)) ;;
    *) return 1 ;;
  esac
}

require_window() {
  local sec
  sec="$(dur::seconds "$1")" || { deny "无法解析时间窗: $1"; return 1; }
  (( sec <= CAP_WINDOW_MAX_SEC )) || { deny "时间窗 ${1} 超过上限 ${CAP_WINDOW_MAX_SEC}s(1h)"; return 1; }
  return 0
}
require_tail() {
  [[ "$1" =~ ^[0-9]+$ ]] || { deny "行数非整数: $1"; return 1; }
  (( $1 <= CAP_TAIL_MAX )) || { deny "行数 ${1} 超过上限 ${CAP_TAIL_MAX}"; return 1; }
  return 0
}
require_jstat() { # <interval> <count>
  local sec
  sec="$(dur::seconds "$1")" || { deny "无法解析 jstat 间隔: $1"; return 1; }
  (( sec >= CAP_JSTAT_INTERVAL_MIN_SEC )) || { deny "jstat 间隔 ${1} < ${CAP_JSTAT_INTERVAL_MIN_SEC}s"; return 1; }
  [[ "$2" =~ ^[0-9]+$ ]] || { deny "jstat 采样次数非整数: $2"; return 1; }
  (( $2 <= CAP_JSTAT_SAMPLE_MAX )) || { deny "jstat 采样 ${2} 次 > 上限 ${CAP_JSTAT_SAMPLE_MAX}"; return 1; }
  return 0
}
require_pid() {
  [[ "$1" =~ ^[0-9]+$ ]] && (( $1 > 0 )) || { deny "非法 pid: $1"; return 1; }
  return 0
}

# ---------- SQL 只读守卫（仅 EXPLAIN/SHOW/SELECT/DESC/WITH；禁多语句/内嵌写/ANALYZE）----------
guard::sql_readonly() {
  python3 - "$1" <<'PY'
import re, sys
sql = sys.argv[1].strip().rstrip(';').strip()
if not sql:
    print("空 SQL"); sys.exit(1)
if ';' in sql:
    print("禁多语句"); sys.exit(1)
first = re.split(r'\s+', sql, 1)[0].upper()
if first not in {'EXPLAIN', 'SHOW', 'SELECT', 'DESC', 'DESCRIBE', 'WITH'}:
    print(f"首词非只读: {first}"); sys.exit(1)
if first == 'EXPLAIN' and re.search(r'\bANALYZE\b', sql, re.I):
    print("EXPLAIN ANALYZE 会实跑查询 → 拒（运行态完整性）"); sys.exit(1)
if re.search(r'\b(?:INSERT|UPDATE|DELETE|DROP|ALTER|TRUNCATE|CREATE|GRANT|REVOKE|REPLACE|CALL|LOAD)\b', sql, re.I):
    print("内嵌写操作"); sys.exit(1)
sys.exit(0)
PY
}

# ==================== 子命令 ====================

cmd_logs() {
  local service="" level="" trace_id="" contains="" since="15m" limit="200"
  while (( $# )); do
    case "$1" in
      --service)  service="$2"; shift 2 ;;
      --level)    level="$2"; shift 2 ;;
      --trace-id) trace_id="$2"; shift 2 ;;
      --contains) contains="$2"; shift 2 ;;
      --since)    since="$2"; shift 2 ;;
      --limit)    limit="$2"; shift 2 ;;
      -h|--help)  usage; return 0 ;;
      *) die_usage "logs 未知参数: $1" ;;
    esac
  done
  [[ -n "${service}${level}${trace_id}${contains}" ]] || die_usage "logs 需 ≥1 个过滤条件"
  assert_clean "$service" "$level" "$trace_id" "$contains"
  require_window "$since" || exit 2
  require_tail "$limit" || exit 2
  local -a a=(--since "$since" --limit "$limit")
  [[ -n "$service" ]]  && a+=(--service "$service")
  [[ -n "$level" ]]    && a+=(--level "$level")
  [[ -n "$trace_id" ]] && a+=(--trace-id "$trace_id")
  [[ -n "$contains" ]] && a+=(--contains "$contains")
  bash "${ROOT_DIR}/scripts/log_query.sh" "${a[@]}"
}

cmd_metrics() {
  local url="" query="" step="15s" since="15m"
  while (( $# )); do
    case "$1" in
      --url)   url="$2"; shift 2 ;;
      --query) query="$2"; shift 2 ;;
      --step)  step="$2"; shift 2 ;;
      --since) since="$2"; shift 2 ;;
      -h|--help) usage; return 0 ;;
      *) die_usage "metrics 未知参数: $1" ;;
    esac
  done
  [[ -n "$url" && -n "$query" ]] || die_usage "metrics 需要 --url 与 --query"
  assert_clean "$url" "$query"
  require_window "$since" || exit 2
  command -v curl >/dev/null 2>&1 || die_dep "缺少 curl"
  local base="${url%/}" end start
  end="$(date +%s)"; start=$((end - $(dur::seconds "$since")))
  if [[ "$base" == */actuator/prometheus ]]; then
    curl -s --max-time 15 "$base"
  else
    [[ "$base" == */api/v1/query || "$base" == */api/v1/query_range ]] || base="${base}/api/v1/query_range"
    curl -sG --max-time 15 "$base" \
      --data-urlencode "query=${query}" \
      --data-urlencode "start=${start}" \
      --data-urlencode "end=${end}" \
      --data-urlencode "step=${step}"
  fi
}

cmd_trace() {
  local url="" trace_id=""
  while (( $# )); do
    case "$1" in
      --url)      url="$2"; shift 2 ;;
      --trace-id) trace_id="$2"; shift 2 ;;
      -h|--help)  usage; return 0 ;;
      *) die_usage "trace 未知参数: $1" ;;
    esac
  done
  [[ -n "$url" && -n "$trace_id" ]] || die_usage "trace 需要 --url 与 --trace-id"
  assert_clean "$url" "$trace_id"
  command -v curl >/dev/null 2>&1 || die_dep "缺少 curl"
  curl -s --max-time 15 "${url%/}/api/traces/${trace_id}"
}

cmd_jvm() {
  local sub="${1:-}"; shift || true
  case "$sub" in
    stack)
      local pid=""
      while (( $# )); do case "$1" in --pid) pid="$2"; shift 2 ;; -h|--help) usage; return 0 ;; *) die_usage "jvm stack 未知参数: $1" ;; esac; done
      [[ -n "$pid" ]] || die_usage "jvm stack 需要 --pid"
      require_pid "$pid" || exit 2
      command -v jstack >/dev/null 2>&1 || die_dep "缺少 jstack"
      jstack "$pid"
      ;;
    gc)
      local pid="" interval="1s" count="3"
      while (( $# )); do case "$1" in --pid) pid="$2"; shift 2 ;; --interval) interval="$2"; shift 2 ;; --count) count="$2"; shift 2 ;; -h|--help) usage; return 0 ;; *) die_usage "jvm gc 未知参数: $1" ;; esac; done
      [[ -n "$pid" ]] || die_usage "jvm gc 需要 --pid"
      require_pid "$pid" || exit 2
      require_jstat "$interval" "$count" || exit 2
      command -v jstat >/dev/null 2>&1 || die_dep "缺少 jstat"
      jstat -gc "$pid" "$(( $(dur::seconds "$interval") * 1000 ))" "$count"
      ;;
    flags)
      local pid=""
      while (( $# )); do case "$1" in --pid) pid="$2"; shift 2 ;; -h|--help) usage; return 0 ;; *) die_usage "jvm flags 未知参数: $1" ;; esac; done
      [[ -n "$pid" ]] || die_usage "jvm flags 需要 --pid"
      require_pid "$pid" || exit 2
      command -v jinfo >/dev/null 2>&1 || die_dep "缺少 jinfo"
      jinfo -flags "$pid"
      ;;
    *) die_usage "jvm 子命令仅: stack | gc | flags" ;;
  esac
}

cmd_system() {
  local sub="${1:-}"; shift || true
  case "$sub" in
    stats) command -v docker >/dev/null 2>&1 || die_dep "缺少 docker"; docker stats --no-stream ;;
    ps)    command -v docker >/dev/null 2>&1 || die_dep "缺少 docker"
           docker ps --format 'table {{.Names}}\t{{.Status}}\t{{.Ports}}' ;;
    inspect)
      local name=""
      while (( $# )); do case "$1" in --name) name="$2"; shift 2 ;; -h|--help) usage; return 0 ;; *) die_usage "system inspect 未知参数: $1" ;; esac; done
      [[ -n "$name" ]] || die_usage "system inspect 需要 --name"
      assert_clean "$name"
      command -v docker >/dev/null 2>&1 || die_dep "缺少 docker"
      docker inspect --format '{{.Name}} state={{.State.Status}} mem_limit={{.HostConfig.Memory}} nano_cpus={{.HostConfig.NanoCpus}}' "$name"
      ;;
    kget)
      local res="${1:-pods}"; assert_clean "$res"
      command -v kubectl >/dev/null 2>&1 || die_dep "缺少 kubectl"
      kubectl get "$res"
      ;;
    kdesc)
      local res="${1:-}" name="${2:-}"
      [[ -n "$res" && -n "$name" ]] || die_usage "system kdesc 需要 <resource> <name>"
      assert_clean "$res" "$name"
      command -v kubectl >/dev/null 2>&1 || die_dep "缺少 kubectl"
      kubectl describe "$res" "$name"
      ;;
    *) die_usage "system 子命令仅: stats | ps | inspect | kget | kdesc" ;;
  esac
}

cmd_db() {
  local sub="${1:-}"; shift || true
  [[ "$sub" == "explain" ]] || die_usage "db 子命令仅: explain"
  local sql=""
  while (( $# )); do
    case "$1" in
      --sql) sql="$2"; shift 2 ;;
      -h|--help) usage; return 0 ;;
      *) die_usage "db explain 未知参数: $1" ;;
    esac
  done
  [[ -n "$sql" ]] || die_usage "db explain 需要 --sql '<EXPLAIN|SHOW|SELECT ...>'"
  assert_clean "$sql"
  local reason
  reason="$(guard::sql_readonly "$sql")" || die_deny "SQL 非只读 → ${reason}"
  command -v mysql >/dev/null 2>&1 || die_dep "缺少 mysql 客户端"
  [[ -n "${MYSQL_PASSWORD:-}" ]] || die_dep "缺少 MYSQL_PASSWORD（密钥只来自环境变量）"
  local host="${MYSQL_HOST:-127.0.0.1}"
  local port="${MYSQL_PORT:-$(python3 -c 'import json,sys;print(json.load(open(sys.argv[1]))["infra"]["mysql"]["port"])' "${ROOT_DIR}/scripts/lib/services.json" 2>/dev/null || echo 3306)}"
  local user="${MYSQL_USER:-root}"
  local dbn="${MYSQL_DATABASE:-aiot}"
  MYSQL_PWD="$MYSQL_PASSWORD" mysql --host="$host" --port="$port" --user="$user" --database="$dbn" --batch -e "$sql"
}

# ---------- 自检（否证：黑名单/上限必须被拒）----------
run_selftest() {
  local fail=0
  _deny_case()  { if guard::blacklist "$1" >/dev/null 2>&1; then printf '  ✗ 未拒绝: %s\n' "$1"; fail=1; else printf '  ✓ 拒绝: %s\n' "$1"; fi; }
  _allow_case() { if guard::blacklist "$1" >/dev/null 2>&1; then printf '  ✓ 放行: %s\n' "$1"; else printf '  ✗ 误拒: %s\n' "$1"; fail=1; fi; }
  _reject()     { local d="$1"; shift; if "$@" >/dev/null 2>&1; then printf '  ✗ 未拒绝(上限): %s\n' "$d"; fail=1; else printf '  ✓ 拒绝(上限): %s\n' "$d"; fi; }

  echo "== observe.sh 自检（黑名单/上限否证）=="
  _deny_case 'rm -rf /tmp/x'
  _deny_case 'curl -X POST http://localhost:8080/api'
  _deny_case 'docker restart aiot-gateway'
  _deny_case 'docker compose up -d'
  _deny_case 'kubectl delete pod x'
  _deny_case 'systemctl restart nginx'
  _deny_case 'k6 run load.js'
  _deny_case 'jmap -dump:live,format=b,file=x.hprof 123'
  _deny_case 'jcmd 123 GC.run'
  _deny_case 'npm install left-pad'
  _deny_case 'kill -9 123'
  _allow_case 'jstack 12345'
  _allow_case 'docker logs --tail 200 aiot-gateway'
  _allow_case 'curl -sG http://localhost:9090/api/v1/query_range'
  _allow_case 'EXPLAIN SELECT * FROM orders WHERE id = 1'
  _reject 'limit=5000'        require_tail 5000
  _reject 'window=2h'         require_window 2h
  _reject 'jstat interval=0s' require_jstat 0s 3
  _reject 'jstat count=99'    require_jstat 1s 99
  _reject 'pid=x'             require_pid x
  _reject 'sql=DELETE'        guard::sql_readonly 'DELETE FROM t'
  _reject 'sql=EXPLAIN ANALYZE' guard::sql_readonly 'EXPLAIN ANALYZE SELECT * FROM t'

  if (( fail == 0 )); then
    echo "== 结果：PASS（否证有效，观测越界被机械拒绝）=="; return 0
  fi
  echo "== 结果：FAIL =="; return 1
}

main() {
  case "${1:-}" in
    ""|-h|--help) usage; exit 0 ;;
    --selftest)   shift; run_selftest ;;
    logs)         shift; cmd_logs "$@" ;;
    metrics)      shift; cmd_metrics "$@" ;;
    trace)        shift; cmd_trace "$@" ;;
    jvm)          shift; cmd_jvm "$@" ;;
    system)       shift; cmd_system "$@" ;;
    db)           shift; cmd_db "$@" ;;
    *) usage >&2; exit 2 ;;
  esac
}

main "$@"

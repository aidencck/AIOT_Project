#!/usr/bin/env bash
# ======================================================================
# check_metering.sh — 商业化计量底座门禁（T1）
#
# 目的：把「商业化计量底座是否落地」从散文声明降维成**可判定谓词**——校验
#       T1 三件套互相匹配，漂移即 rc=1，供 CI 阻断：
#         (a) Flyway 迁移 V1_1_21__commercial_metering.sql 存在，且含三张表
#             usage_metering / tenant_plan / tenant_quota；
#         (b) 服务接口 MeteringService 与实现 MeteringServiceImpl 源文件存在；
#         (c) 实现类含 recordUsage / tryConsumeQuota / exportBilling 三方法名。
#
# 依据：docs/adr/0014-commercialization-metering-and-self-service-scope.md
#       docs/tasks/COMMERCIALIZATION_CORE_TASKS.md（T1）
#       .agents/product-metrics-card.md（GAP-01/02/03）
#
# 用法：bash scripts/check_metering.sh
# 输出：单行机读 verdict JSON（键：predicate/value/threshold/pass/evidence/blockers）
# 退出码：0=通过；1=存在缺口
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

MIG="aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_21__commercial_metering.sql"
IFACE="aiot-device-service/src/main/java/com/aiot/device/service/MeteringService.java"
IMPL="aiot-device-service/src/main/java/com/aiot/device/service/impl/MeteringServiceImpl.java"

blockers=()
checks_total=0
checks_pass=0

# ---- (a) 迁移存在 + 三张表 ----
checks_total=$((checks_total + 1))
if [ -f "$ROOT/$MIG" ]; then
  checks_pass=$((checks_pass + 1))
else
  blockers+=("migration_missing:$MIG")
fi
for t in usage_metering tenant_plan tenant_quota; do
  checks_total=$((checks_total + 1))
  if [ -f "$ROOT/$MIG" ] && grep -Eq "CREATE TABLE +IF NOT EXISTS .${t}." "$ROOT/$MIG"; then
    checks_pass=$((checks_pass + 1))
  else
    blockers+=("table_missing:$t")
  fi
done

# ---- (b) 接口 + 实现源文件存在 ----
for f in "$IFACE" "$IMPL"; do
  checks_total=$((checks_total + 1))
  if [ -f "$ROOT/$f" ]; then
    checks_pass=$((checks_pass + 1))
  else
    blockers+=("source_missing:$f")
  fi
done

# ---- (c) 实现类含三方法名 ----
for m in recordUsage tryConsumeQuota exportBilling; do
  checks_total=$((checks_total + 1))
  if [ -f "$ROOT/$IMPL" ] && grep -q "$m" "$ROOT/$IMPL"; then
    checks_pass=$((checks_pass + 1))
  else
    blockers+=("method_missing:$m")
  fi
done

# ---- 汇总 verdict ----
pass=false
[ ${#blockers[@]} -eq 0 ] && pass=true

blk=""
if [ ${#blockers[@]} -gt 0 ]; then
  for b in "${blockers[@]}"; do
    b_esc="${b//\"/}"
    if [ -z "$blk" ]; then blk="\"$b_esc\""; else blk="$blk,\"$b_esc\""; fi
  done
fi

printf '{"predicate":"metering_base_ready","value":"%s/%s","threshold":"%s","pass":%s,"evidence":["%s","%s","%s","%s"],"blockers":[%s]}\n' \
  "$checks_pass" "$checks_total" "$checks_total" "$pass" \
  "$MIG" "$IFACE" "$IMPL" "usage_metering|tenant_plan|tenant_quota" "$blk"

if [ "$pass" = "true" ]; then exit 0; else exit 1; fi

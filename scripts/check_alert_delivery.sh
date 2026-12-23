#!/usr/bin/env bash
# ======================================================================
# check_alert_delivery.sh — 告警触达链路门禁（AC-P0-06）
#
# 目的：把「告警触达（规则命中 → 通知派发 → 通道投递 → 审计）」降维成**可判定谓词**：
#       (a) 通知派发实现链存在：NotificationDispatchService（dispatch 方法）+
#           RuleActionExecutor 调用它（规则命中 → 派发可达）+ ≥1 通道实现 + 投递审计事件；
#       (b) 触达埋点存在：告警触达时延/成功率 Micrometer 指标（P95≤60s / 成功率≥99%）。
#       任一处缺失即 rc=1（(b) 缺埋点即判「触达不可度量」，不得声称达标）。
#
# 依据：docs/product/PRODUCT_STRATEGY_PRD.md §7 AC-P0-06
#       阈值/口径 SSOT：.trae/governance/gates.json → alert_delivery
#
# 用法：bash scripts/check_alert_delivery.sh
# 输出：单行机读 verdict JSON（键：predicate/value/threshold/pass/evidence/blockers）
# 退出码：0=通过；1=存在缺口
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DISPATCH="aiot-rule-engine/src/main/java/com/aiot/rule/notify/NotificationDispatchService.java"
EXECUTOR="aiot-rule-engine/src/main/java/com/aiot/rule/service/RuleActionExecutor.java"
CHANNEL="aiot-rule-engine/src/main/java/com/aiot/rule/notify/NotificationChannel.java"
WECOM="aiot-rule-engine/src/main/java/com/aiot/rule/notify/WeComRobotNotificationChannel.java"
METRIC_SCAN="aiot-rule-engine/src/main"

blockers=()
checks_total=0
checks_pass=0

# ---- (a1) 派发实现类存在 ----
checks_total=$((checks_total + 1))
if [ -f "$ROOT/$DISPATCH" ]; then checks_pass=$((checks_pass + 1)); else blockers+=("dispatch_missing:$DISPATCH"); fi

# ---- (a2) dispatch 方法存在 ----
checks_total=$((checks_total + 1))
if [ -f "$ROOT/$DISPATCH" ] && grep -q "dispatch(" "$ROOT/$DISPATCH"; then checks_pass=$((checks_pass + 1)); else blockers+=("dispatch_method_missing"); fi

# ---- (a3) 投递审计事件存在（每次投递写审计 = 链路可追踪）----
checks_total=$((checks_total + 1))
if [ -f "$ROOT/$DISPATCH" ] && grep -q "NOTIFICATION_SENT" "$ROOT/$DISPATCH"; then checks_pass=$((checks_pass + 1)); else blockers+=("dispatch_audit_missing:NOTIFICATION_SENT"); fi

# ---- (a4) 规则命中 → 派发 可达（RuleActionExecutor 调用 dispatch）----
checks_total=$((checks_total + 1))
if [ -f "$ROOT/$EXECUTOR" ] && grep -q "notificationDispatchService.dispatch(" "$ROOT/$EXECUTOR"; then checks_pass=$((checks_pass + 1)); else blockers+=("rule_action_wiring_missing:$EXECUTOR"); fi

# ---- (a5) ≥1 通知通道实现 ----
checks_total=$((checks_total + 1))
if [ -f "$ROOT/$CHANNEL" ] && [ -f "$ROOT/$WECOM" ]; then checks_pass=$((checks_pass + 1)); else blockers+=("channel_impl_missing"); fi

# ---- (b) 触达埋点（时延/成功率指标）存在 ----
checks_total=$((checks_total + 1))
if grep -rEq "aiot\.alert|aiot\.notify|notify.*(latency|delivery|successful).*(Counter|Timer|DistributionSummary)" "$ROOT/$METRIC_SCAN" 2>/dev/null; then
  checks_pass=$((checks_pass + 1))
else
  blockers+=("alert_delivery_metric_absent(no-P95<=60s/success>=99%-埋点)")
fi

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

printf '{"predicate":"alert_delivery_chain_and_metric","value":"%s/%s","threshold":"%s","pass":%s,"evidence":["%s","%s","%s"],"blockers":[%s]}\n' \
  "$checks_pass" "$checks_total" "$checks_total" "$pass" \
  "$DISPATCH" "$EXECUTOR" "metric_scan=$METRIC_SCAN" "$blk"

if [ "$pass" = "true" ]; then exit 0; else exit 1; fi

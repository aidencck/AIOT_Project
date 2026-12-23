#!/usr/bin/env bash
# ======================================================================
# check_ha_readiness.sh — 生产高可用（HA）就绪门禁（AC-P1-02）
#
# 目的：把「生产 HA 就绪（关键服务副本 ≥ 2 且存在 HPA）」降维成**可判定谓词**。
#       权威判据 = k8s/helm（HA/HPA 的真实承载路径）。校验：
#         (a) 生产 compose 交付路径（compose/compose.prod.yml + docker-compose.yml）
#             须显式声明部署语义：或为关键服务声明横向副本（replicas/deploy），
#             或显式标注为单节点 profile（token: single-node-profile）——禁静默单节点；
#         (b) k8s/helm（values.yaml 基底 + values-prod.yaml 生产覆盖）关键服务
#             replicas ≥ 2 且 HPA 启用（hpa.enabled=true），模板含
#             autoscaling/v2 HorizontalPodAutoscaler。
#       任一缺口即 rc=1（对齐 known-risks R10：compose prod = 单节点 profile，HA 由 k8s 承载）。
#
# 依据：docs/product/PRODUCT_STRATEGY_PRD.md §7 AC-P1-02
#       .trae/knowledge/known-risks.md（R10 生产主交付路径单节点）
#       阈值/口径 SSOT：.trae/governance/gates.json → ha_readiness（min_replicas=2）
#
# 用法：bash scripts/check_ha_readiness.sh
# 输出：单行机读 verdict JSON（键：predicate/value/threshold/pass/evidence/blockers）
# 退出码：0=通过；1=存在缺口
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

MIN_REPLICAS="${HA_MIN_REPLICAS:-2}"
PROD_COMPOSE="${PROD_COMPOSE_FILE:-compose/compose.prod.yml}"
BASE_COMPOSE="${BASE_COMPOSE_FILE:-docker-compose.yml}"
VALUES="${HELM_VALUES_FILE:-k8s/helm/values.yaml}"
VALUES_PROD="${HELM_VALUES_PROD_FILE:-k8s/helm/values-prod.yaml}"
TEMPLATE="${HELM_SERVICE_TEMPLATE:-k8s/helm/templates/services.yaml}"
KEY_SERVICES="${HA_KEY_SERVICES:-gateway authService deviceService homeService ruleEngine shadowService mqttAdapter dataParser}"

blockers=()
checks_total=0
checks_pass=0

# ---- (a) 生产 compose 交付路径须显式声明部署语义（横向副本 或 单节点标注），禁静默单节点 ----
#      HA 权威承载 = k8s/helm（见 b–d）；compose prod overlay 若定位为单节点 profile，
#      必须显式标注 single-node-profile（对齐 known-risks R10），否则判静默单节点 → rc=1。
checks_total=$((checks_total + 1))
compose_hits=0
for _c in "$PROD_COMPOSE" "$BASE_COMPOSE"; do
  [ -f "$ROOT/$_c" ] || continue
  _n="$(grep -Ec '^[[:space:]]*(replicas:|deploy:)' "$ROOT/$_c" 2>/dev/null)"
  compose_hits=$((compose_hits + ${_n:-0}))
done
compose_marker="false"
if [ -f "$ROOT/$PROD_COMPOSE" ] && grep -q "single-node-profile" "$ROOT/$PROD_COMPOSE"; then
  compose_marker="true"
fi
if [ "$compose_hits" -ge 1 ] || [ "$compose_marker" = "true" ]; then
  checks_pass=$((checks_pass + 1))
else
  blockers+=("prod_compose_deploy_semantics_undeclared:${PROD_COMPOSE}(neither replicas nor single-node-profile)")
fi

# ---- (b) k8s/helm 生产 profile：关键服务 replicas ≥ 2 且 HPA 启用 ----
BASE_ROWS=""
if [ -f "$ROOT/$VALUES" ]; then
  BASE_ROWS="$(awk '
    /^services:[[:space:]]*$/ { insvc=1; next }
    insvc && /^[^[:space:]]/ { insvc=0 }
    insvc && /^  [A-Za-z][A-Za-z0-9_]*:[[:space:]]*$/ { svc=$1; sub(/:$/,"",svc); inhpa=0; next }
    insvc && /^    replicas:/ { rep[svc]=$2; next }
    insvc && /^    hpa:[[:space:]]*$/ { inhpa=1; next }
    insvc && /^    [A-Za-z]/ { inhpa=0 }
    inhpa && /^      enabled:/ { en[svc]=$2; inhpa=0 }
    END { for (s in rep) printf "%s %s %s\n", s, rep[s], (s in en ? en[s] : "na") }
  ' "$ROOT/$VALUES")"
fi

vsvc_missing=""; vrep_bad=""; vhpa_bad=""
for ks in $KEY_SERVICES; do
  row="$(printf '%s\n' "$BASE_ROWS" | awk -v s="$ks" '$1==s{print; exit}')"
  if [ -z "$row" ]; then vsvc_missing="$vsvc_missing $ks"; continue; fi
  r="$(printf '%s' "$row" | awk '{print $2}')"
  e="$(printf '%s' "$row" | awk '{print $3}')"
  if ! [ "${r:-0}" -ge "$MIN_REPLICAS" ] 2>/dev/null; then vrep_bad="$vrep_bad ${ks}=${r}"; fi
  [ "$e" = "true" ] || vhpa_bad="$vhpa_bad ${ks}=${e}"
done

checks_total=$((checks_total + 1))
if [ -z "$vsvc_missing" ]; then checks_pass=$((checks_pass + 1)); else blockers+=("helm_key_services_missing:${vsvc_missing}"); fi

checks_total=$((checks_total + 1))
if [ -z "$vrep_bad" ]; then checks_pass=$((checks_pass + 1)); else blockers+=("helm_replicas_below_${MIN_REPLICAS}:${vrep_bad}"); fi

checks_total=$((checks_total + 1))
if [ -z "$vhpa_bad" ]; then checks_pass=$((checks_pass + 1)); else blockers+=("helm_hpa_not_enabled:${vhpa_bad}"); fi

# ---- (c) HPA 模板存在（autoscaling/v2 HorizontalPodAutoscaler）----
checks_total=$((checks_total + 1))
if [ -f "$ROOT/$TEMPLATE" ] && grep -q "HorizontalPodAutoscaler" "$ROOT/$TEMPLATE" && grep -q "autoscaling/v2" "$ROOT/$TEMPLATE"; then
  checks_pass=$((checks_pass + 1))
else
  blockers+=("hpa_template_missing:$TEMPLATE")
fi

# ---- (d) 生产覆盖（values-prod）不得把副本降到 < MIN ----
checks_total=$((checks_total + 1))
if [ -f "$ROOT/$VALUES_PROD" ]; then
  prod_bad=""
  for r in $(grep -E '^[[:space:]]+replicas:' "$ROOT/$VALUES_PROD" | awk '{print $2}'); do
    [ "$r" -ge "$MIN_REPLICAS" ] 2>/dev/null || prod_bad="$prod_bad $r"
  done
  if [ -z "$prod_bad" ]; then checks_pass=$((checks_pass + 1)); else blockers+=("prod_override_replicas_below_${MIN_REPLICAS}:${prod_bad}"); fi
else
  blockers+=("helm_values_prod_missing:$VALUES_PROD")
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

mode_suffix=""
[ "${compose_marker:-false}" = "true" ] && [ "${compose_hits:-0}" -eq 0 ] && mode_suffix=",single-node-annotated"

printf '{"predicate":"prod_key_services_replicas_and_hpa","value":"compose_replicas=%s%s","threshold":">=%s","pass":%s,"evidence":["%s","%s","%s","%s"],"blockers":[%s]}\n' \
  "$compose_hits" "$mode_suffix" "$MIN_REPLICAS" "$pass" \
  "$PROD_COMPOSE" "$VALUES" "$VALUES_PROD" "$TEMPLATE" "$blk"

if [ "$pass" = "true" ]; then exit 0; else exit 1; fi

#!/usr/bin/env bash
# ======================================================================
# check_gate_selftest.sh — 元门禁（F1 有效性哨兵）：证明「门禁不是空壳」
#
# 目的：对 gates.json 中 negative_test.runnable=true 的治理维度，**实际执行**
#       其否证动作——注入一处故障 → 跑对应门禁 → 断言 门禁 RC==expect_rc → 还原现场。
#       任一步骤不符即 RC=1。堵死「写个 exit 0 脚本 + 置 mechanized 即可刷
#       governance_landing_ratio」的递归自指漏洞。
#
# 口径 SSOT = .trae/governance/gates.json 的 governance_dimensions.dimensions[]：
#   - 参与范围 = negative_test.runnable == true 的维度（本脚本从 SSOT 读取，不硬编码清单）
#   - 期望退出码 = negative_test.expect_rc
#   若 SSOT 声明某维度 runnable 但本脚本无对应注入口 → 判失败（SSOT↔实现漂移）。
#
# 用法：
#   bash scripts/check_gate_selftest.sh            # 跑全部 runnable 维度
#   bash scripts/check_gate_selftest.sh <dim_id>   # 跑单个维度（如 service_table）
# 退出码：0=全部 runnable 门禁均通过否证；1=存在空壳/漂移门禁；2=参数/SSOT 错误
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT" || exit 2

TARGET="${1:-all}"

# 从 SSOT 读取「声明为可实跑否证」的维度清单（唯一事实源，禁硬编码）
GATE_RUNNABLE="$(python3 -c '
import json
try:
    d = json.load(open(".trae/governance/gates.json", encoding="utf-8"))
    dims = d["governance_dimensions"]["dimensions"]
except Exception as e:
    import sys; print("", end=""); sys.exit(3)
print(" ".join(x["id"] for x in dims if (x.get("negative_test") or {}).get("runnable") is True))
' 2>/dev/null)" || { echo "[ERROR] gates.json 读取失败" >&2; exit 2; }

if [ -z "$GATE_RUNNABLE" ]; then
  echo "[ERROR] SSOT 中无 negative_test.runnable=true 的维度" >&2; exit 2
fi

# 本脚本实现了注入口的维度（与 SSOT 交集须完整，否则判漂移）
IMPLEMENTED="service_table maturity_status service_responsibility rule_mirror risk_register capability_closure metering_closure api_doc api_route api_error_code user_task_closure user_journey_closure findings_triage static_xss"

backup_file()  { cp "$1" "$1.selftest.bak"; }
restore_file() { [ -f "$1.selftest.bak" ] && mv "$1.selftest.bak" "$1"; }

# 统一执行器：$1=dim  $2=file  $3=python 注入表达式  $4=门禁命令  $5=期望 RC
run_case() {
  local dim="$1" file="$2" inject="$3" gate="$4" expect="${5:-1}"
  local rc=0
  [ -f "$file" ] || { echo "  ✗ $dim: 目标文件缺失 $file"; return 1; }
  backup_file "$file"
  if ! python3 -c "$inject"; then
    restore_file "$file"; echo "  ✗ $dim: 注入失败（未匹配锚点）"; return 1
  fi
  bash -c "$gate" >/dev/null 2>&1; rc=$?
  restore_file "$file"
  if [ "$rc" = "$expect" ]; then
    echo "  ✓ $dim: 注入故障 → 门禁 RC=${rc}（== expect ${expect}）否证有效"; return 0
  fi
  echo "  ✗ $dim: 注入故障 → 门禁 RC=${rc}（≠ expect ${expect}）疑似空壳门禁"; return 1
}

# 单个维度实跑
run_dim() {
  case "$1" in
    service_table)
      run_case service_table ".trae/knowledge/architecture-map.md" '
import pathlib
p=pathlib.Path(".trae/knowledge/architecture-map.md"); t=p.read_text(encoding="utf-8")
t2=t.replace("| 8080 |","| 9999 |",1)
assert t2!=t,"未匹配端口 8080"
p.write_text(t2,encoding="utf-8")' \
        "bash scripts/check_code_doc_drift.sh" 1 ;;
    maturity_status)
      run_case maturity_status ".trae/knowledge/architecture-map.md" '
import pathlib,re
p=pathlib.Path(".trae/knowledge/architecture-map.md"); t=p.read_text(encoding="utf-8")
t2,n=re.subn(r"(\| aiot-gateway \|[^\n]*?)稳定( \|)", r"\g<1>演进中\g<2>", t, count=1)
assert n==1,"未匹配 gateway 成熟度"
p.write_text(t2,encoding="utf-8")' \
        "bash scripts/check_code_doc_drift.sh" 1 ;;
    service_responsibility)
      run_case service_responsibility ".trae/knowledge/architecture-map.md" '
import pathlib,re
p=pathlib.Path(".trae/knowledge/architecture-map.md"); t=p.read_text(encoding="utf-8")
t2,n=re.subn(r"(\| aiot-gateway \| \d+ \| )[^\n|]+?(\s*\[gap:[^\]]*\])?( \|)", r"\g<1>篡改职责\g<3>", t, count=1)
assert n==1,"未匹配 gateway 职责列"
p.write_text(t2,encoding="utf-8")' \
        "bash scripts/check_code_doc_drift.sh" 1 ;;
    risk_register)
      run_case risk_register ".trae/knowledge/known-risks.md" '
import pathlib,re
p=pathlib.Path(".trae/knowledge/known-risks.md"); t=p.read_text(encoding="utf-8")
t2,n=re.subn(r"(^\| S1 \|.*\| )[^|\n]+( \|\s*)$", r"\g<1>⟨selftest-非法状态⟩\g<2>", t, count=1, flags=re.M)
assert n==1,"未匹配 S1 状态列"
p.write_text(t2,encoding="utf-8")' \
        "bash scripts/check_risk_register.sh" 1 ;;
    rule_mirror)
      # 从 SSOT 取首个锚点的首个副本 token，删除其出现 → D5 层2 副本漂移
      run_case rule_mirror "docs/development_standards.md" '
import json,pathlib
d=json.load(open(".trae/governance/gates.json",encoding="utf-8"))
a=d["drift"]["rule_mirror"]["anchors"][0]
rel=list(a["mirrors"].keys())[0]; tok=a["mirrors"][rel][0]
p=pathlib.Path(rel); t=p.read_text(encoding="utf-8")
assert tok in t, f"token {tok} 不在 {rel}"
p.write_text(t.replace(tok,"",1),encoding="utf-8")' \
        "bash scripts/check_code_doc_drift.sh" 1 ;;
    capability_closure)
      # 取消勾选「已闭环能力（device-lifecycle）所依赖的任务 1.1」→ 注册表 closed=true 与
      # PROJECT_STATUS 声明不一致 → C3 CLOSURE 应触发 RC=1（治『声明闭环但产品未闭环』）
      run_case capability_closure "docs/PROJECT_STATUS.md" '
import pathlib,re
p=pathlib.Path("docs/PROJECT_STATUS.md"); t=p.read_text(encoding="utf-8")
t2,n=re.subn(r"(\*\s*)\[x\](\s*\*\*任务\s*1\.1)", r"\g<1>[ ]\g<2>", t, count=1, flags=re.I)
assert n==1,"未匹配任务 1.1 勾选态"
p.write_text(t2,encoding="utf-8")' \
        "bash scripts/check_capability_closure.sh" 1 ;;
    metering_closure)
      # 从计费实现类移除 computeBill 方法名 → check_metering.sh 的 billing_method_missing
      # 断言应触发 RC=1（治「计量/计费/账单三件套回退」开环：能力声明闭环但守护门禁失效）
      run_case metering_closure "aiot-device-service/src/main/java/com/aiot/device/service/impl/BillingServiceImpl.java" '
import pathlib
p=pathlib.Path("aiot-device-service/src/main/java/com/aiot/device/service/impl/BillingServiceImpl.java")
t=p.read_text(encoding="utf-8")
assert "computeBill" in t,"未匹配 computeBill 锚点"
p.write_text(t.replace("computeBill","__selftest_removed__"),encoding="utf-8")' \
        "bash scripts/check_metering.sh" 1 ;;
    api_doc)
      # 向派生索引 docs/api_index.md 注入一条虚构端点 → check_api_doc_drift.sh 的
      # GHOST 维度应触发 RC=1（治「文档虚构 /api/... 端点」漂移）
      run_case api_doc "docs/api_index.md" '
import pathlib
p=pathlib.Path("docs/api_index.md"); t=p.read_text(encoding="utf-8")
assert "aiot-device-service" in t, "api_index.md 锚点缺失"
p.write_text(t.rstrip("\n")+"\n- GHOST /api/v1/__selftest_ghost__\n",encoding="utf-8")' \
        "bash scripts/check_api_doc_drift.sh" 1 ;;
    api_route)
      # 从 SSOT 移除 dead_route_allowlist 的 /api/v1/auth/** → 该 `/api/` 谓词段（网关有谓词但
      # manifest 无端点）成为未豁免死路由 → check_api_route_coverage.sh 的 DEAD_ROUTE 应触发 RC=1
      # （治「网关死路由（恒 404）/ 端点未路由」漂移）
      run_case api_route ".trae/governance/gates.json" '
import json,pathlib
p=pathlib.Path(".trae/governance/gates.json"); d=json.loads(p.read_text(encoding="utf-8"))
al=d["drift"]["api_route"]["dead_route_allowlist"]
assert "/api/v1/auth/**" in al, "auth 死路由 allowlist 缺失"
al.remove("/api/v1/auth/**")
p.write_text(json.dumps(d,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")' \
        "bash scripts/check_api_route_coverage.sh" 1 ;;
    api_error_code)
      # 篡改 docs/api_error_codes.md 中某条错误码（投影与 ResultCode.java 不一致）→
      # check_error_code_doc.sh（内部 gen_error_codes.py --check）应触发 RC=1
      # （治「错误码目录文档手改 / 与代码漂移」）
      run_case api_error_code "docs/api_error_codes.md" '
import pathlib
p=pathlib.Path("docs/api_error_codes.md"); t=p.read_text(encoding="utf-8")
assert "| 200 | SUCCESS |" in t, "api_error_codes.md 锚点缺失"
p.write_text(t.replace("| 200 | SUCCESS |","| 999 | SUCCESS |",1),encoding="utf-8")' \
        "bash scripts/check_error_code_doc.sh" 1 ;;
    user_task_closure)
      # 向用户任务注册表注入一条指向不存在文件的假证据 → 证据不可达 →
      # check_user_task_closure.sh 的 T1 EVIDENCE 应触发 RC=1
      # （治「用户任务有入口无结果回执 / 证据虚构」开环）
      run_case user_task_closure ".trae/governance/user-task-register.json" '
import json,pathlib
p=pathlib.Path(".trae/governance/user-task-register.json"); d=json.loads(p.read_text(encoding="utf-8"))
ts=d.get("tasks") or []
t=next((x for x in ts if x.get("evidence")), None)
assert t is not None,"无含 evidence 的任务"
t["evidence"][0]={"kind":"test_file","ref":"scripts/__selftest_ghost__.sh"}
p.write_text(json.dumps(d,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")' \
        "bash scripts/check_user_task_closure.sh" 1 ;;
    user_journey_closure)
      # 把旅程首个阶段的任务引用改为不存在的任务 id → 悬空引用 →
      # check_user_journey_closure.sh 的 J1 TASK_REF 应触发 RC=1
      # （治「用户旅程阶段引用悬空任务/能力 / 旅程与实际任务脱节」）
      run_case user_journey_closure ".trae/governance/user-journey-register.json" '
import json,pathlib
p=pathlib.Path(".trae/governance/user-journey-register.json"); d=json.loads(p.read_text(encoding="utf-8"))
j=(d.get("journeys") or [])[0]
s=(j.get("stages") or [])[0]
assert s.get("tasks"),"首个阶段无 tasks"
s["tasks"]=["__SELFTEST_NO_SUCH_TASK__"]
p.write_text(json.dumps(d,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")' \
        "bash scripts/check_user_journey_closure.sh" 1 ;;
    findings_triage)
      # 把 F1 的裁决列由合法枚举值改为非法值 → check_findings_triage.sh 的
      # F0 SCHEMA（decision 不在枚举）应触发 RC=1
      # （治「执行期发现台账写成自由文本 / 无裁决」开环）
      run_case findings_triage ".trae/knowledge/known-risks.md" '
import pathlib,re
p=pathlib.Path(".trae/knowledge/known-risks.md"); t=p.read_text(encoding="utf-8")
t2,n=re.subn(r"(^\| F1 \|.*?\| )defer( \|)", r"\g<1>⟨selftest-非法裁决⟩\g<2>", t, count=1, flags=re.M)
assert n==1,"未匹配 F1 裁决列"
p.write_text(t2,encoding="utf-8")' \
        "bash scripts/check_findings_triage.sh" 1 ;;
    static_xss)
      # 把 app.js 中已转义的 ${escapeHtml(x.deviceName || "")} 改回未转义成员直插 ${x.deviceName} →
      # check_xss_static.sh 的 static_xss_unescaped 应触发 RC=1（治「管理后台存储型 XSS 回归」，风险 S3）
      run_case static_xss "aiot-device-service/src/main/resources/static/admin/app.js" '
import pathlib
p=pathlib.Path("aiot-device-service/src/main/resources/static/admin/app.js"); t=p.read_text(encoding="utf-8")
old="${escapeHtml(x.deviceName || \"\")}"
assert old in t,"未匹配 deviceName 转义锚点"
p.write_text(t.replace(old,"${x.deviceName}",1),encoding="utf-8")' \
        "bash scripts/check_xss_static.sh" 1 ;;
    *)
      echo "  ! $1: 无注入口实现（SSOT 声明 runnable 但脚本缺失 → 漂移）"; return 2 ;;
  esac
}

echo "== 元门禁自检（F1 有效性哨兵）=="
echo "  SSOT 声明 runnable：$GATE_RUNNABLE"
echo "  脚本已实现注入口：$IMPLEMENTED"

# 校验 SSOT ⊆ 实现（声明了却测不了 = 漂移）
missing=0
for d in $GATE_RUNNABLE; do
  case " $IMPLEMENTED " in *" $d "*) ;; *) echo "  ✗ 漂移：SSOT 声明 $d runnable 但无注入口实现"; missing=1 ;; esac
done
[ "$missing" = 1 ] && exit 1

# 选择执行集
if [ "$TARGET" = "all" ]; then
  SET="$GATE_RUNNABLE"
else
  case " $GATE_RUNNABLE " in *" $TARGET "*) SET="$TARGET" ;; *)
    echo "[ERROR] 维度 $TARGET 不在 SSOT runnable 清单内" >&2; exit 2 ;;
  esac
fi

FAIL=0
for d in $SET; do
  run_dim "$d" || FAIL=1
done

if [ "$FAIL" = 0 ]; then
  echo "== 结果：全部 $([ "$TARGET" = all ] && echo "$(echo $SET | wc -w | tr -d ' ')" || echo 1) 个 runnable 维度均通过否证 =="
  exit 0
else
  echo "== 结果：存在未通过否证的门禁（疑似空壳） =="
  exit 1
fi

#!/usr/bin/env bash
# ======================================================================
# check_tenant_coverage.sh — 多租户 tenant_id 全覆盖门禁（AC-P1-01）
#
# 目的：把「全部业务表均含 tenant_id 列」从散文声明降维成**可判定谓词**——
#       扫描 aiot-db-migrator 的 Flyway 迁移 SQL（db/migration/**/*.sql）中
#       全部 CREATE TABLE，排除：
#         (a) tenant —— 租户主数据表本身（无 tenant_id 归属语义）；
#         (b) flyway_schema_history_* —— Flyway 迁移元数据表（非业务表）。
#       每张业务表须在迁移集中获得 tenant_id 列（内联列 或
#       ALTER TABLE ... ADD COLUMN `tenant_id`），覆盖须 = 100%，否则 rc=1。
#
# 依据：docs/product/PRODUCT_STRATEGY_PRD.md §7 AC-P1-01
#       docs/adr/0004-*《多租户隔离模型》
#       阈值/口径 SSOT：.trae/governance/gates.json → tenant_coverage（coverage_min=100）
#
# 用法：bash scripts/check_tenant_coverage.sh
# 输出：单行机读 verdict JSON（键：predicate/value/threshold/pass/evidence/blockers）
# 退出码：0=通过（覆盖=100%）；1=存在缺口
# ======================================================================
set -u

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

MIG_DIR="${MIGRATION_DIR:-aiot-db-migrator/src/main/resources/db/migration}"
COVERAGE_MIN="${TENANT_COVERAGE_MIN:-100}"

blockers=()
checks_total=0
checks_pass=0

# ---- 收集迁移 SQL（确定性排序）----
SQL_FILES=()
while IFS= read -r _f; do
  [ -n "$_f" ] && SQL_FILES+=("$_f")
done < <(find "$ROOT/$MIG_DIR" -type f -name '*.sql' 2>/dev/null | sort)

# ---- (a) 迁移目录 / SQL 文件存在 ----
checks_total=$((checks_total + 1))
if [ ${#SQL_FILES[@]} -ge 1 ]; then
  checks_pass=$((checks_pass + 1))
else
  blockers+=("migration_sql_missing:$MIG_DIR")
fi

# ---- (b) 扫描全部迁移：统计「业务表」与「已获 tenant_id 的业务表」----
TOTAL=0
COV=0
MISS=""
if [ ${#SQL_FILES[@]} -ge 1 ]; then
  # 去除整行注释（-- 开头）→ 拼接为单流 → 按 ';' 切分为语句后逐条判定
  SCAN="$(grep -hv '^[[:space:]]*--' "${SQL_FILES[@]}" | tr '\n' ' ')"
  AWKROW="$(printf '%s' "$SCAN" | awk -v RS=';' '
    {
      s=$0
      if (s ~ /CREATE TABLE/) {
        n=s; sub(/.*CREATE TABLE[[:space:]]+(IF NOT EXISTS[[:space:]]+)?/, "", n)
        if (substr(n,1,1)=="`"){sub(/^`/,"",n);sub(/`.*/,"",n)} else {sub(/[^A-Za-z0-9_].*/,"",n)}
        if (n!="" && n!="tenant" && n !~ /^flyway_schema_history/) {
          created[n]=1
          if (index(s,"tenant_id")>0) covered[n]=1
        }
      } else if (s ~ /ALTER TABLE/) {
        n=s; sub(/.*ALTER TABLE[[:space:]]+/, "", n)
        if (substr(n,1,1)=="`"){sub(/^`/,"",n);sub(/`.*/,"",n)} else {sub(/[^A-Za-z0-9_].*/,"",n)}
        if (n!="" && index(s,"tenant_id")>0 && index(s,"ADD COLUMN")>0) covered[n]=1
      }
    }
    END {
      t=0; c=0; m=""
      for (k in created){ t++; if (covered[k]) c++; else m=m " " k }
      printf "%d %d%s\n", t, c, m
    }')"
  TOTAL="${AWKROW%% *}"; _rest="${AWKROW#* }"; COV="${_rest%% *}"; MISS="${_rest#* }"
  [ "$MISS" = "${COV}" ] && MISS=""
fi

# ---- (c) 覆盖率 = 100% ----
checks_total=$((checks_total + 1))
if [ "${TOTAL:-0}" -ge 1 ] && [ "${COV:-0}" -eq "${TOTAL:-0}" ]; then
  checks_pass=$((checks_pass + 1))
else
  blockers+=("tenant_coverage_below_${COVERAGE_MIN}:${COV:-0}/${TOTAL:-0}${MISS}")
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

printf '{"predicate":"business_tables_tenant_id_coverage","value":"%s/%s","threshold":"%s%%","pass":%s,"evidence":["%s/**/*.sql","V1_1_13__multi_tenant.sql+V1_0_7__multi_tenant.sql(ALTER ADD tenant_id)"],"blockers":[%s]}\n' \
  "${COV:-0}" "${TOTAL:-0}" "$COVERAGE_MIN" "$pass" "$MIG_DIR" "$blk"

if [ "$pass" = "true" ]; then exit 0; else exit 1; fi

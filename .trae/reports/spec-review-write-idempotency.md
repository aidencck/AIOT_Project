# Spec Review — 边界类变更 AC 对齐报告（统一写幂等 / Idempotency-Key）

- 报告目的：对照任务卡 T-API-6「统一写幂等（Idempotency-Key）」的 AC-1~AC-7，独立核验本次**边界类** diff
  （`**/*Idempot*` ∈ `gates.json → spec_review.boundary_globs`）是否落地，逐条判定「实现 / 缺失 / 偏离」。
- 基线：HEAD `e2e43a7`（工作区未提交）。
- 产出者：spec-reviewer（独立验证 Agent）。
- AC 来源说明：无对应 Sprint AC（`docs/sprints/*` 未覆盖统一写幂等），故以本任务卡 T-API-6 的 AC-1~AC-7 为验收标准。
  裁决留痕见 `docs/adr/0006-write-idempotency-key-contract.md`。

## 1. 边界类变更清单（触发本门禁）

| 边界类文件 | 类别 | 关联验收项 |
|---|---|---|
| `aiot-common/src/main/java/com/aiot/common/idempotency/IdempotencyKeyFilter.java` | 幂等（`**/*Idempot*`） | AC-1 / AC-2 / AC-3 / AC-4 / AC-5 / AC-6 / AC-7 |
| `aiot-common/src/test/java/com/aiot/common/idempotency/IdempotencyKeyFilterTest.java` | 幂等（`**/*Idempot*`） | AC-1 ~ AC-7（回归证据） |

> 同批非边界类变更（计入 AC 对齐）：`com/aiot/common/api/ResultCode.java`（新增 `IDEMPOTENT_REPLAY(40902)`）、
> `com/aiot/common/exception/GlobalExceptionHandler.java`（穷尽 switch 补 `IDEMPOTENT_REPLAY -> CONFLICT` 分支）、
> `docs/api_error_codes.md`（错误码投影同步）。

## 2. 逐条 AC 判定表

| AC | 判定 | 证据（文件 / 行 / 测试名） |
|---|---|---|
| AC-1 写方法携带键且键未被占用 → 正常执行链路 | 实现 | `IdempotencyKeyFilter.java` `setIfAbsentString(...)==true` 分支；测试 `shouldProceedWhenKeyClaimedSuccessfully_AC1_AC6`（`verify(filterChain).doFilter(...)`） |
| AC-2 同键重复请求 → HTTP 409 + 业务码 40902，链路不执行 | 实现 | `IdempotencyKeyFilter.java#writeReplay`（409 + `Result.fail(IDEMPOTENT_REPLAY)`）；测试 `shouldReturn409WhenDuplicateKey_AC2`（断言 status=409、body `"code":40902`、`verify(filterChain, never())`） |
| AC-3 非写方法或未携带键 → 完全透传，Redis 零调用 | 实现 | `IdempotencyKeyFilter.java` 透传守卫；测试 `shouldPassThroughWhenMethodNotWritable_AC3` / `shouldPassThroughWhenHeaderMissing_AC3`（`verifyNoInteractions(redisUtils)`） |
| AC-4 链路抛异常或响应 ≥500 → 释放幂等键，允许安全重试 | 实现 | `IdempotencyKeyFilter.java` try/catch/finally + `releaseIfHeld`；测试 `shouldReleaseKeyWhenChainThrows_AC4` / `shouldReleaseKeyWhenResponseIsServerError_AC4` |
| AC-5 `aiot.idempotency.enabled=false` → 全透传 | 实现 | `IdempotencyKeyFilter.java` `!enabled` 守卫；测试 `shouldPassThroughWhenDisabled_AC5` |
| AC-6 幂等键租户感知（经 `RedisUtils.buildKey`） | 实现 | `IdempotencyKeyFilter.java` `redisUtils.buildKey("api","idem",key)`；测试 `shouldProceedWhenKeyClaimedSuccessfully_AC1_AC6`（`verify(redisUtils).buildKey("api","idem",KEY)`） |
| AC-7 TTL 默认 1800s，可配置 | 实现 | `@Value("${aiot.idempotency.ttl-seconds:1800}")`；测试 `shouldUseConfiguredTtl_AC7`（900s 生效） |

## 3. 独立验证证据

- 定向单测：`mvn -pl aiot-common -am -q test` → 退出码 **0**。
- 单测明细：`aiot-common/target/surefire-reports/com.aiot.common.idempotency.IdempotencyKeyFilterTest.txt`
  → `Tests run: 8, Failures: 0, Errors: 0, Skipped: 0`。
- 跨模块定向：`mvn -pl aiot-common,aiot-device-service,aiot-home-service -am -q test` → 退出码 **0**。
- 全量：`mvn -q -T1C test` → 退出码 **0**（`FULL_EXIT=0`；日志 ERROR 行均为测试内预期日志，非构建失败）。
- 编译依赖修复：新增 `ResultCode` 常量触发 `GlobalExceptionHandler` 穷尽 switch 编译失败，已补
  `case SHADOW_VERSION_CONFLICT, IDEMPOTENT_REPLAY -> HttpStatus.CONFLICT;`，编译恢复。
- 门禁覆盖确认：边界类清单含
  `aiot-common/src/main/java/com/aiot/common/idempotency/IdempotencyKeyFilter.java` 与
  `aiot-common/src/test/java/com/aiot/common/idempotency/IdempotencyKeyFilterTest.java`（见第 4 节，均 PASS）。

## 4. 门禁结果（真实退出码）

| 门禁命令 | 退出码 |
|---|---|
| `bash scripts/check_adr_gate.sh` | 0 |
| `bash scripts/check_spec_review_gate.sh` | 0 |
| `bash scripts/check_vibe_gates.sh` | 0 |
| `bash scripts/check_code_doc_drift.sh` | 0 |
| `bash scripts/check_gate_first.sh` | 0 |
| `bash scripts/check_gate_selftest.sh` | 0 |
| `bash scripts/check_trae_baseline.sh` | 0 |

## 5. 结论

- AC-1 ~ AC-7 全部判定**实现**，无「缺失 / 偏离」项。
- 边界类变更（`IdempotencyKeyFilter.java` / `IdempotencyKeyFilterTest.java`）已有 AC 对齐报告 + ADR-0006 裁决留痕。
- 判定：**SPEC_REVIEW PASS**。

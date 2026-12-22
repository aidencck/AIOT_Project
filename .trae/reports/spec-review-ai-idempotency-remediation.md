# Spec Review — 边界类变更 AC 对齐报告（AI 闭环幂等 / 终态整改）

- 报告目的：对照 A08 整体验收的 P0/P1 整改项（即本轮「验收标准」来源），独立核验本次**边界类** diff 是否落地，逐条判定「实现 / 缺失 / 偏离」。
- 基线：`enforce_from=72146c64a711cf81d8937cbf12dfdd28455954af`；HEAD `e2e43a7`（工作区未提交）。
- 产出者：spec-reviewer（独立验证 Agent）。
- AC 来源说明：本轮整改无对应 Sprint AC（`docs/sprints/SPRINT_01/02_ACCEPTANCE.md` 未覆盖幂等/重试上限），故以 `docs/architecture-deliverables/A08_整体验收报告_2026-12-22.md` §「P0 / P1」为验收标准。裁决留痕见 `docs/adr/0003-ai-loop-idempotency-and-terminal-state.md`。

## 1. 边界类变更清单（触发本门禁）

| 边界类文件 | 类别 | 关联验收项 |
|---|---|---|
| `aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_11__ai_idempotency_constraints.sql` | 迁移（db/migration + *.sql） | A08 P0-2 / P0-3 / P0-4 / P0-5 |
| `aiot-auth-service/src/test/java/com/aiot/auth/config/InternalTokenAuthFilterTest.java` | 鉴权（*Auth* / *Token*） | A08 P1「auth `InternalTokenAuthFilter` 无测试」 |
| `aiot-common/src/main/java/com/aiot/common/security/DeviceSecretCodec.java` 及 `V1_1_9__*` / `AuthServiceImpl.java` | 安全 / 迁移 / 鉴权 | A08 P1-F1 相关；已由 `spec-review-e2e43a7.md` + `ADR-0002` 覆盖，本报告不重复主判 |

> 同批非边界类变更（计入 AC 对齐）：`AiDiagnosisService.java`（`resolveDiagnosisId`/`deterministicId`/`ingestEdgeReport` 查重/`feedback` 确定性键/`requeueCaseTask` 上限）、`AiDiagnosisRecordRepository`/`AiFeedbackRecordRepository`/`AiMysqlRecordReader`、`AiCaseMaterializationTask`(+`status`)/`AiCaseMaterializationTaskRepository`、`.gitignore`（P0-1）。
> 说明：`V1_1_10__device_command_loop.sql`、`V1_1_12__telemetry_persistence.sql`、`edge/contracts/*.schema.json` 属 data-plane（D5/W2.3）变更，非本报告主判范围。

## 2. 逐条验收判定

| 验收项（A08） | 判定 | 证据（文件/行/测试） | 说明 |
|---|---|---|---|
| P0-1 aiot-data-parser 源码未入库 | 实现 | `.gitignore` 由 `data/` 改为锚定 `/data/`（附 `/training/data/` 显式忽略）；`git ls-files aiot-data-parser` 含 16 项（pom + 15 src）；`git check-ignore` 对 `.../data/*.java` 返回 rc=1（误伤解除） | fresh clone 可构建前提恢复 |
| P0-2 诊断幂等键随机化 | 实现 | `AiDiagnosisService.java#L607` `UUID.nameUUIDFromBytes((sceneType+":"+eventId))`；单测 `shouldDeriveDeterministicDiagnosisIdFromEventId` | 有 eventId 时派生定值，无 eventId 退化为随机（兼容直连诊断） |
| P0-3 边缘上报无查重 | 实现 | `AiDiagnosisService.java#L241` `findByEventIdAndSceneType` 命中即返回既有诊断；`AiDiagnosisRecordRepository.findByEventIdAndSceneType`；单测 `shouldDeduplicateEdgeReportByEventIdAndSceneType` | 入库前查重 + DB 唯一约束 `(event_id, scene_type)` 双保险 |
| P0-4 反馈幂等键随机化 | 实现 | `AiDiagnosisService.java#L326` 先 `findByDiagnosisIdAndOperatorId` 查重，命中返回 `DUPLICATE_FEEDBACK`（`#L335`）；确定性 `feedback_id`；唯一约束 `(diagnosis_id, operator_id)`；单测 `shouldReturnExistingFeedbackWhenDuplicateSubmission` | — |
| P0-5 案例物化重试无终止条件 | 实现 | `AiDiagnosisService.java#L48` `MAX_RETRY_COUNT=5`、`#L50` `TASK_STATUS_DEAD="DEAD"`、`#L578-L582` 达上限置 `DEAD` 且 `log.warn`；`listPending/countPending/findOldestQueuedAt` 排除 `DEAD`；单测 `shouldMarkCaseTaskDeadWhenRetryLimitReached` / `shouldIncrementRetryCountBelowLimit` | 对齐 `ai_mysql_write_outbox` dead_letter 范式 |
| P1 auth `InternalTokenAuthFilter` 无测试 | 实现 | `InternalTokenAuthFilterTest`（4 用例） | 补齐鉴权边界回归 |
| P1 home 越权无测试 | 实现 | `RoomServiceImplTest`（3 用例，`updateRoom/deleteRoom` 归属校验 → `BusinessException(FORBIDDEN)`） | 非边界类（计入 AC 对齐） |
| P1-F1 Helm 未注入 `AIOT_DEVICE_SECRET_KEY` | 实现 | `k8s/helm/templates/_secrets.yaml` + `services.yaml`（auth/device 条件 `secretKeyRef`）；`values.yaml`（含 dev/staging/prod）`secrets.aiotDeviceSecretKey: ""` | values 默认空强制外部注入，杜绝明文降级 |

## 3. 独立验证证据

- 全量构建+单测：`mvn -T1C -q clean test` → `MVN_EXIT=0`（11/11 模块，0 失败）。
- 定向：`mvn -pl aiot-data-parser -am test` → `Tests run: 16, Failures: 0`（P0-1 恢复后含 `shouldParseProductKeyAndDeviceNameFromTopicForTelemetry`）。
- rule-engine：`AiDiagnosisServiceTest` 含 5 条幂等/终态用例，全绿。
- 迁移一致性：Flyway 版本唯一性校验 `uniq -d` 无输出（`V1_1_11__ai_idempotency_constraints` 与 `V1_1_12__telemetry_persistence` 已错开，无重号）。
- 门禁：`check_spec_review_gate.sh` / `check_adr_gate.sh` 均 rc=0。

## 4. 结论

- P0-1 / P0-2 / P0-3 / P0-4 / P0-5 均判定**实现**；P1 测试盲区（auth 过滤鉴权、home 越权）与 P1-F1（Helm 密钥注入）判定**实现**。
- 无「缺失」项；幂等键设计与重试终态语义已在 `ADR-0003` 留痕裁决。
- 判定：**SPEC_REVIEW PASS**（边界类变更有 AC 对齐报告 + ADR 裁决）。

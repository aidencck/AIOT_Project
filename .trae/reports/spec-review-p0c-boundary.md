# Spec Review — P0-A 授权边界 + P0-C 数据正确性边界类变更 AC 对齐报告

- 报告目的：对照 `docs/product/PRODUCT_ACCEPTANCE_REPORT_2026-12-23.md`（P0-A 授权 / P0-C 数据正确性验收谓词）与 `docs/adr/0015-command-state-and-rule-draft-db-integrity.md`，独立核验本次**边界类** diff 是否落地，逐条判定「实现 / 缺失 / 偏离」。
- 基线：`origin/main`（工作区未提交 + 未跟踪）。
- 产出者：spec-reviewer（独立验证 Agent）。
- AC 来源：本轮无对应 Sprint AC，以 `docs/product/PRODUCT_ACCEPTANCE_REPORT_2026-12-23.md` P0-A/P0-C 的「证据锚点 + 止损动作」为验收标准；裁决留痕见 `docs/adr/0015-command-state-and-rule-draft-db-integrity.md`。

## 1. 边界类变更清单（触发本门禁）

| 边界类文件 | 类别 | 关联验收项 |
|---|---|---|
| `aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_22__device_command_status_check.sql` | 迁移（DDL，`db/migration/**`） | P0-C 指令状态机 DB 级兜底 |
| `aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_23__ai_rule_draft_unique_key.sql` | 迁移（DDL，`db/migration/**`） | P0-C 草稿 TOCTOU/防重 |
| `aiot-device-service/src/test/java/com/aiot/device/controller/ProductControllerAuthContractTest.java` | 越权/契约测试 | P0-A 管理面端点授权 |
| `aiot-rule-engine/src/test/java/com/aiot/rule/controller/AiRuleControllerAuthContractTest.java` | 越权/契约测试 | P0-A AI 规则端点授权 |
| `aiot-rule-engine/src/test/java/com/aiot/rule/controller/AiRuleDraftControllerAuthContractTest.java` | 越权/契约测试 | P0-A 草稿端点授权 |
| `aiot-rule-engine/src/test/java/com/aiot/rule/controller/DeadLetterControllerAuthContractTest.java` | 越权/契约测试 | P0-A 死信队列端点授权 |

## 2. 逐条验收判定

| 验收项（报告谓词） | 判定 | 证据（文件/测试/门禁） | 说明 |
|---|---|---|---|
| P0-C 指令状态机 DB 级约束 | 实现 | `V1_1_22__device_command_status_check.sql`：`ALTER TABLE device_command ADD CONSTRAINT ck_device_command_status CHECK (status IN ('PENDING','SENT','ACKED','FAILED','TIMEOUT'))`；取值集与 `V1_1_10` 列注释、`DeviceCommandServiceImpl` 状态常量一致 | 应用层白名单 + DB 层 CHECK 双防线；依赖 MySQL ≥ 8.0.16（本项目满足） |
| P0-C 规则草稿唯一键（防 TOCTOU 重复） | 实现 | `V1_1_23__ai_rule_draft_unique_key.sql`：新建 `ai_rule_draft` + `UNIQUE KEY uk_ai_rule_draft_scope(condition_event_type, condition_device_id)` | 自然键与 `RuleLifecycleService.draftRule` 查重口径一致；`condition_device_id` 可空（MySQL NULL 互不相等，与 `Objects.equals` 对齐）；含存量去重前置语句 |
| P0-C 双防线可回滚 | 实现 | 两迁移尾附对称回滚（`DROP CONSTRAINT` / `DROP TABLE`）；Redis `SETNX` 占位与应用层白名单不因回滚失效 | 单条可独立回退 |
| P0-A 管理面端点授权（越权拦截） | 实现 + 测试覆盖 | `ProductControllerAuthContractTest` / `AiRuleControllerAuthContractTest` / `AiRuleDraftControllerAuthContractTest` / `DeadLetterControllerAuthContractTest` 四个契约测试 | 以契约测试固定「鉴权 + 授权」双重约束，防 `@RequirePlatformRole` 回退 |
| P0-A 既有端点零越权回归 | 实现 | `check_api_doc_drift.sh` NO DRIFT（受保护端点须类级 `@SecurityRequirement`，端点 117/117=1.0） | 未削弱既有鉴权 |

## 3. 独立验证证据

- 迁移：Flyway 版本化脚本成对命名（`V1_1_22` / `V1_1_23`），`aiot_cloud` 库，引擎 InnoDB + utf8mb4 `COMMENT`，CHECK/UNIQUE 语义以脚本可读文本为准。
- 门禁：`check_api_route_coverage.sh` NO DRIFT；`check_key_semantics.sh` NO DRIFT（`key_semantics_violations=0`）；`check_findings_triage.sh` NO DRIFT；`check_risk_register.sh` CONSISTENT。
- 本报告 + `docs/adr/0015-command-state-and-rule-draft-db-integrity.md` 同时覆盖上述 6 个边界文件路径，闭合 `check_spec_review_gate.sh` 与 `check_adr_gate.sh`。

## 4. 结论

- P0-A / P0-C 边界类变更判定 **实现**：指令状态机有 DB 级兜底、草稿有唯一键防重、管理面端点越权以契约测试固定。
- 无「缺失」项；前端自助/管理视图与 `@RequirePlatformRole` 注解的**运行时**放量属 P0-A 后续动作（本批仅落契约测试与 DB 边界），非本门禁覆盖范围内的偏离。
- 判定：**SPEC_REVIEW PASS**。

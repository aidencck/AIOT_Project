# ADR-0012：统一错误码域段分配与目录投影门禁

| 项 | 内容 |
|---|---|
| 状态 | 已接受 |
| 日期 | 2026-12-22 |
| 决策人 | TL / 架构（API 数据面） |
| 关联风险 | 见 `.trae/knowledge/known-risks.md`（错误码口径分裂 / 无域段规约导致的新增码裸奔） |
| 关联需求/PR | 任务卡 T-API-12「错误码规约 + 目录投影生成器门禁」；T-API-13「网关错误契约收口」补齐网关传输语义码 |
| 取代/被取代 | 无 |

## 背景与问题

错误码 SSOT 为 `aiot-common/src/main/java/com/aiot/common/api/ResultCode.java`，文档投影为
`docs/api_error_codes.md`（`fact_source: code`，禁手改）。决策前存在三处结构缺口：

1. **无编码规约**：14 个枚举的 code 取值（`200/500/400/40001/40002/40901/404/405/401/403/40401/40402/50301/40902`）
   虽隐式分为「传输语义码」与「5 位业务域码」两类，但**无书面域段分配表**，新增码可任意取值
   （既可能撞号，也可能落入 1000–39999 保留段）。
2. **投影无机械守护**：`docs/api_error_codes.md` 与 `ResultCode.java` 的一致性**无门禁**——文档可能手改后与代码漂移，
   与已治理的 `gen_api_manifest.py`（API 端点）/`gen_topology.py`（端口拓扑）范式不一致。
3. **业务错误路径用泛化码**：OTA/Home-Room/Provision/租户等域的真实错误路径**直接抛泛化码**
   （如 `VALIDATE_FAILED`/`RESOURCE_NOT_FOUND`/`FAILED`）或纯字符串 message，缺失域语义，前端无法按域精细处置。

不决策的代价：新增错误码无规约→撞号/越界复发；文档与代码漂移不可检；错误响应语义无法收敛到可机读域段。

## 决策

**以「3 位语义族前缀 + 2 位域内序号」为 5 位业务域码唯一编码规约，并以生成器 + 门禁把
`docs/api_error_codes.md` 锁死为 `ResultCode.java` 的机械投影。**

1. **判定边界（强制）**：
   - **传输语义码**：`code < 1000`（对齐 HTTP 传输层语义，即 `code == HTTP 状态码`，如 `200/400/401/403/404/405/429/500/503/504`）；
   - **业务域码**：`code ≥ 40000`（5 位，`DDD` 语义族前缀 + `SS` 域内序号）；
   - **`1000–39999` 为保留未分配段**（任何 code 不得落入）。
2. **域段分配表（5 位业务域码 = 3 位语义族前缀 DDD + 2 位域内序号，区间 `[DDD*100+1, DDD*100+99]`）**：

   | 域 | 语义族前缀 DDD | 域段区间 | 已分配码 |
   |---|---|---|---|
   | 通用参数 | 400 | 40001–40099 | 40001 `PARAM_MISSING`、40002 `REQUEST_BODY_INVALID` |
   | 认证鉴权 | 401 | 40101–40199 | 40101 `PROVISION_TOKEN_INVALID`（本次） |
   | 鉴权/越权 | 403 | 40301–40399 | （保留；传输语义码 403） |
   | 资源/设备 | 404 | 40401–40499 | 40401 `DEVICE_NOT_FOUND` |
   | 产品 | 404 | 40401–40499 | 40402 `PRODUCT_NOT_FOUND` |
   | Home/Room | 404 | 40401–40499 | 40403 `ROOM_NOT_FOUND`（本次） |
   | 租户 tenant | 404 | 40401–40499 | 40404 `TENANT_NOT_FOUND`（本次） |
   | 影子 | 409 | 40901–40999 | 40901 `SHADOW_VERSION_CONFLICT` |
   | 冲突/幂等 | 409 | 40901–40999 | 40902 `IDEMPOTENT_REPLAY`、40904 `TENANT_MEMBER_EXISTS`（本次） |
   | OTA | 409 | 40901–40999 | 40903 `OTA_FIRMWARE_ALREADY_EXISTS`（本次） |
   | 依赖不可用 / DLQ 运维 | 503 | 50301–50399 | 50301 `DEVICE_OFFLINE` |
   | Rule/规则 | 400 | 40001–40099 | （保留：未发现纯规则域语义错误路径，见「影响面」） |

   说明：多个域可共享同一语义族前缀（如 `404` 资源不存在族含设备/产品/房间/租户），
   域内序号在族前缀内唯一即可；**新增码必须落上表声明的域段内，且全局 `code` 不重复**。
3. **目录投影机械化**：新增 `scripts/gen_error_codes.py`（正则解析 `ResultCode.java`，按枚举**声明顺序**
   重写 `docs/api_error_codes.md` 表格区，frontmatter/标题/说明块原样保留，支持 `--check`）与
   `scripts/check_error_code_doc.sh`（透传退出码），并入 CI job `doc-code-drift-guard`；
   `drift.api_error_code` 与 `governance_dimensions → api_error_code` 登记于 `.trae/governance/gates.json`。
4. **规约的可执行投影**：新增 JUnit5 测试
   `aiot-common/src/test/java/com/aiot/common/api/ResultCodeTest.java`，断言
   ①所有枚举 `code` 无重复；②每个业务域码落在其域段区间内（映射表=本 ADR 域段分配表的可执行投影，不允许跳过）；
   ③传输语义码（<1000）与业务域码（≥40000）判定边界与生成器/文档一致。

## 备选方案

| 方案 | 说明 | 成本 | 风险 | 结论 |
|---|---|---|---|---|
| A（采纳） | 3 位语义族前缀 + 2 位域内序号；生成器 + 门禁 + JUnit 投影；有界补齐域语义码 | 中 | 需新增脚本/门禁/测试，并同步 `GlobalExceptionHandler` 穷举 switch | 采纳：规约可机读、投影可门禁、与既有 `gen_*`/`check_*` 范式一致 |
| B | 仅补文档域段表，不上生成器/门禁 | 低 | 文档手改即漂移、无可判定谓词（沦为纸面规约） | 否决：违背 GATE-FIRST「门禁先行」 |
| C | 不改编号，仅对新增码做 code 唯一性校验 | 低 | 无域段语义，前端无法按域处置；保留段仍可被误用 | 否决：未解决「域语义不可机读」根因 |

## 影响面

| 维度 | 影响 | 需同步项 |
|---|---|---|
| 表结构 | 无 | — |
| 服务职责 | 无 | `.trae/knowledge/architecture-map.md` §1 + `scripts/lib/services.json`（本次无变更） |
| 错误码/契约 | 新增 5 个域语义枚举并改写原泛化码抛出点；`GlobalExceptionHandler.resolveHttpStatus` 穷举 switch 补 case | `ResultCode.java` + `docs/api_error_codes.md`（生成器重写）+ `ResultCodeTest` |
| 路由/接口 | 无（响应体 `Result.code` 语义更精确，HTTP 状态按族映射：404→NOT_FOUND / 409→CONFLICT / 401→UNAUTHORIZED） | Gateway `application.yml`（无需改） |
| 事件/DTO | 配网拒绝事件的 `code` 字段随 `PROVISION_TOKEN_INVALID` 收敛（`DEVICE_PROVISION_REJECTED`） | `edge/contracts/*.schema.json`（字段类型不变） |
| 治理/门禁 | 新增 `api_error_code` 维度（`anchor=code`，含 `negative_test`）与 `drift.api_error_code` PMI | `.trae/governance/gates.json` + `scripts/check_gate_selftest.sh` + CI `doc-code-drift-guard` |

**Rule/规则域未补齐**：`aiot-rule-engine` 现存错误路径仅有 `AiRuleController`/`AiPersistenceHistoryQueryService`
的入参校验（`VALIDATE_FAILED`），**无「规则语义」错误**（如规则不存在/规则版本冲突）；按「不做占位式枚举」约束
**本次不新增 Rule 域枚举**，域段 `400xx` 保留待真实路径出现。**DLQ/运维域同样不新增**：`DeadLetterQueueService`
抛出的是 `IllegalArgumentException`（运维/编程错误，非 `BusinessException` 泛化码），不属本规约受众。

## 落地子任务拆分

1. `ResultCode.java` 新增 `PROVISION_TOKEN_INVALID(40101)`/`ROOM_NOT_FOUND(40403)`/`TENANT_NOT_FOUND(40404)`/
   `OTA_FIRMWARE_ALREADY_EXISTS(40903)`/`TENANT_MEMBER_EXISTS(40904)`，并改写对应抛出点
   （`OtaServiceImpl`/`ProvisionServiceImpl`/`TenantServiceImpl`/`RoomServiceImpl`）与 `GlobalExceptionHandler` switch。
   验收：`mvn -pl aiot-common,aiot-device-service,aiot-home-service -am test` 全绿。
2. `scripts/gen_error_codes.py` + `scripts/check_error_code_doc.sh` + 生成 `docs/api_error_codes.md`。
   验收：`python3 scripts/gen_error_codes.py --check` rc=0；`bash scripts/check_error_code_doc.sh` rc=0。
3. `ResultCodeTest`（域段区间/唯一性/判定边界）。验收：`mvn -pl aiot-common -am test` 全绿（19 枚举）。
4. 门禁接线：`.trae/governance/gates.json`（`drift.api_error_code` + dimensions）+ `check_gate_selftest.sh` 注入口 + CI step。
   验收：`bash scripts/check_gate_selftest.sh api_error_code` rc=0（否证有效）。
5. 边界留痕：本 ADR。验收：`bash scripts/check_adr_gate.sh` rc=0。

## 回滚策略

- 代码回滚（单模块粒度）：移除本次新增的 5 个枚举与对应的抛出点改动，恢复为原泛化码；同步回滚
  `GlobalExceptionHandler` switch 新增 case、`ResultCodeTest` 与 `docs/api_error_codes.md`（重跑生成器）。
- 门禁回滚：`drift.api_error_code` 与 dimensions `api_error_code` 移除，并移除 CI step 与
  `check_gate_selftest.sh` 注入口，`IMPLEMENTED` 白名单还原。
- 数据回滚：无（纯代码/文档/治理变更）。

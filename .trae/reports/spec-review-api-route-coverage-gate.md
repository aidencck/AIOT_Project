# Spec Review — API 契约升维门禁 + 网关路由覆盖门禁（T-API-9/10 AC 对齐报告）

- 报告目的：对照任务卡 **T-API-9/10**「API 契约升维门禁（G-CONTRACT/METHOD 维）+ 网关路由覆盖门禁（G-ROUTE）」的 AC-1~AC-6，独立核验本次 diff 是否落地，逐条判定「实现 / 缺失 / 偏离」，并附「注入故障→RC=1→还原→复核 RC=0」否证证据。
- 基线：HEAD `aa19818`（工作区未提交）。
- 产出者：spec-reviewer（独立验证 Agent）。
- 位置说明：本任务**未改动** `gates.json → spec_review.boundary_globs` 所列边界类文件（`scripts/check_*.sh` / `gates.json` / `ci-cd.yml` 均非边界类）；工作区内其余边界类变更（鉴权/越权/多租户/迁移等）由并行任务产生，已由既有报告 `spec-review-aa19818.md` 覆盖 HEAD。本报告专对 T-API-9/10 的 AC 对齐。
- 裁决留痕：`docs/adr/0010-api-route-coverage-gate.md`（编号说明见 §6）。

## 1. 变更清单（本任务）

| 文件 | 类别 | 关联 AC |
|---|---|---|
| `scripts/check_api_route_coverage.sh`（新增，+x） | 门禁脚本（G-ROUTE） | AC-1 / AC-3 / AC-4 / AC-5 |
| `scripts/check_api_doc_drift.sh`（修改：新增 METHOD 维） | 门禁脚本（G-CONTRACT） | AC-2 / AC-3 / AC-4 |
| `.trae/governance/gates.json`（新增 `drift.api_route`；`drift.api_doc` 增 method 维；`governance_dimensions` 增 `api_route` 维度） | SSOT | AC-1 / AC-2 / AC-3 |
| `scripts/check_gate_selftest.sh`（`IMPLEMENTED` 增 `api_route`；新增 api_route 注入口） | 元门禁 | AC-3 / AC-4 |
| `.github/workflows/ci-cd.yml`（`doc-code-drift-guard` job 增路由门禁步骤） | CI 接线 | AC-5 |
| `docs/adr/0010-api-route-coverage-gate.md`（新增） | ADR 留痕 | AC-6 |
| `.trae/reports/spec-review-api-route-coverage-gate.md`（本文件） | spec-review 报告 | AC-6 |
| `scripts/lib/api_endpoints.json` + `docs/api_index.md`（重生成/同步） | 派生 SSOT 再同步 | AC-3（见 §6 说明） |

## 2. 逐条 AC 判定表

| AC | 判定 | 证据（文件 / 行为） |
|---|---|---|
| AC-1 脚本存在、可执行、三维可独立触发 | 实现 | `scripts/check_api_route_coverage.sh`（`chmod +x`）；三维 `UNROUTED`/`DEAD_ROUTE`/`INTERNAL_EXPOSED` 各自可独立触发（§4 注入 1/2/3 分别命中） |
| AC-2 doc drift 新增 METHOD 维 | 实现 | `scripts/check_api_doc_drift.sh` `# METHOD` 维（解析 `\| <METHOD> \| \`/path\` \|` 行，与 manifest `(http_method,path)` 比对 → `METHOD_MISMATCH` rc=1；SSOT `drift.api_doc.method_dim_enabled/method_allowlist`）；§4 注入 4 命中 |
| AC-3 两门禁真实状态 RC=0 | 实现 | `check_api_route_coverage.sh` rc=0（NO DRIFT）；`check_api_doc_drift.sh` rc=0（STALE/GHOST/COVERAGE/METHOD 四维全绿），见 §3 |
| AC-4 注入式否证证据入报告 | 实现 | §4 四组「注入→RC=1→还原→RC=0」；且元门禁 `check_gate_selftest.sh` rc=0（api_route/api_doc 实跑否证有效） |
| AC-5 CI 接线 | 实现 | `.github/workflows/ci-cd.yml` `doc-code-drift-guard` job 新增步骤 `Verify gateway route coverage (unrouted / dead-route / internal-exposed)` → `bash scripts/check_api_route_coverage.sh`；`Verify api contract doc drift` 步骤现覆盖 METHOD 维 |
| AC-6 ADR + 报告齐备；`check_adr_gate.sh`/`check_spec_review_gate.sh` rc=0 | 实现 | `docs/adr/0010-api-route-coverage-gate.md`（含背景/决策/备选/影响面/子任务/回滚）；本报告；两门禁 rc=0（§3） |

## 3. 门禁退出码表（本机实测，HEAD aa19818 + 工作区）

| 命令 | 退出码 | 关键输出 |
|---|---|---|
| `bash scripts/check_api_route_coverage.sh` | **0** | NO DRIFT（非内部端点 71 / 谓词 base 14 / 谓词段 15） |
| `bash scripts/check_api_doc_drift.sh` | **0** | NO DRIFT（STALE/GHOST/COVERAGE=105/105=1.0/METHOD） |
| `python3 scripts/gen_api_manifest.py --check` | **0** | OK 105 端点与源一致 |
| `bash scripts/check_adr_gate.sh` | **0** | ADR PASS |
| `bash scripts/check_spec_review_gate.sh` | **0** | SPEC_REVIEW PASS |
| `bash scripts/check_vibe_gates.sh` | **0** | 根规则/快照/模糊门禁通过 |
| `bash scripts/check_code_doc_drift.sh` | **0** | D1–D5 漂移=0 |
| `bash scripts/check_gate_first.sh` | **0** | 三件套齐备 |
| `bash scripts/check_gate_selftest.sh` | **0** | 8 个 runnable 维度否证全通过 |
| `bash scripts/check_trae_baseline.sh` | **0** | 四子系统基线完整 |

## 4. 注入式否证证据（注入 → RC=1 → 还原 → 复核 RC=0）

> 全部注入仅临时改动 SSOT（`gates.json`）/ 文档，脚本内无任何硬编码；每次注入后 `diff` 校验 SSOT 已完全还原。

| # | 注入动作 | 触发维度 | 注入后门禁 RC | 还原后 RC |
|---|---|---|---|---|
| 1 | 从 `drift.api_route.dead_route_allowlist` 移除 `/api/v1/auth/**` | `DEAD_ROUTE`（`/api/v1/auth/**` 谓词下无端点） | **1**（DRIFT DETECTED） | **0** |
| 2 | 临时将 `gateway_config` 指向含 `Path=/api/v1/internal/**` 的配置 | `INTERNAL_EXPOSED`（内部前缀被网关谓词命中） | **1**（DRIFT DETECTED，2 维） | **0** |
| 3 | 临时将 `manifest` 指向含非内部未覆盖端点 `/api/v1/nonexistent/thing` 的清单 | `UNROUTED`（端点无谓词覆盖） | **1**（DRIFT DETECTED，2 维） | **0** |
| 4 | 临时将 `docs/api_index.md` 中 `/api/v1/ai/diagnosis` 方法由 `POST` 改为 `GET` | `METHOD`（`METHOD_MISMATCH`：文档声明 GET，manifest 为 POST） | **1**（DRIFT DETECTED） | **0** |

- SSOT 完整性校验：`diff /tmp/gates.bak .trae/governance/gates.json`（一致）、`diff /tmp/api_index.bak docs/api_index.md`（一致）。
- 元门禁证据：`bash scripts/check_gate_selftest.sh api_route` → `✓ api_route: 注入故障 → 门禁 RC=1（== expect 1）否证有效`；`api_doc` 同理（rc=0）。

## 5. 门禁当前能检出的缺陷清单（生产价值）

| 门禁 / 维度 | 可检出缺陷 | 判定 |
|---|---|---|
| G-ROUTE `UNROUTED` | 后端存在 `/api/**` 非内部端点，但网关无任何 `Path=` 谓词命中 → 端点经网关不可达 | rc=1（`unrouted_allowlist` 豁免，现含 `/api/v1/mqtt/**`，附 `_allowlist_reason`） |
| G-ROUTE `DEAD_ROUTE` | 网关存在 `/api/**` 谓词段，但其下无任何后端端点 → 恒 404 死路由 | rc=1（`dead_route_allowlist` 豁免，现含 `/api/v1/auth/**`，附 `_allowlist_reason`） |
| G-ROUTE `INTERNAL_EXPOSED` | `/api/v1/internal/**` 内部接口被任一网关谓词命中 → 安全边界对外暴露 | rc=1（零豁免） |
| G-CONTRACT `METHOD` | 文档声明的 `(METHOD, path)` 与后端 `(http_method, path)` 不一致（方法错配） | rc=1（`method_allowlist` 豁免） |

### 已知豁免（allowlist）与原因（SSOT `drift.api_route._allowlist_reason`）

- `unrouted`：`/api/v1/mqtt/**` —— mqtt-adapter 为设备入站通道（`MqttIngressController` 内部调用，鉴权后直连），有意不经网关对外路由。
- `dead_route`：`/api/v1/auth/**` —— auth-service 现无 `/api/v1/auth/*` 端点（仅 `/api/v1/emqx/*` 回调），历史遗留谓词，保留待登录端点落地。

## 6. 结论与偏离说明

- **结论**：AC-1~AC-6 全部「实现」，10 条验证命令全绿（§3），否证注入有效（§4），路径/阈值/allowlist 全部下沉 SSOT、脚本零硬编码。
- **偏离 1（ADR 编号）**：任务卡建议编号 `0008`，但工作区已存在 `docs/adr/0008-billing-out-of-scope.md`（并行任务产出）与 `0009-unique-key-tenant-scope-and-soft-delete.md`，为免重号改用 **`0010`**。ADR 门禁按「ADR 内容覆盖 HEAD / 边界文件」判定，不依赖序号，`check_adr_gate.sh` rc=0。
- **偏离 2（派生 SSOT 再同步）**：`check_api_doc_drift.sh` 的 `STALE` 维（复用 `gen_api_manifest.py --check`）在本次开工时 rc=1——工作区内并行任务已改动 `HomeController`/`UserController`/`InternalDeviceCommandController`（新增 6 端点）但未重生成 manifest，属外部条件而非本门禁缺陷。按文件内约定（manifest 错误提示「运行 python3 scripts/gen_api_manifest.py 修正」；`docs/api_index.md` 头部「修改 Controller 后须重跑生成器并同步本文件」）执行 **重生成 + 同步**：manifest 99→105 端点，`docs/api_index.md` 补 6 行（3 行由 COVERAGE 维要求）。未改动任何 Controller / 业务逻辑。

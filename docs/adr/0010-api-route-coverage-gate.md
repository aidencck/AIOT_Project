# ADR-0010：API 契约升维门禁 + 网关路由覆盖门禁（可阻断谓词化）

| 项 | 内容 |
|---|---|
| 状态 | 已接受 |
| 日期 | 2026-12-22 |
| 决策人 | 架构治理（TL / 测试专家） |
| 关联风险 | 见 `.trae/knowledge/known-risks.md`（契约漂移 / 安全边界） |
| 关联需求/PR | 任务卡 T-API-9/10；AC 对齐报告 `.trae/reports/spec-review-api-route-coverage-gate.md` |
| 取代/被取代 | 无 |

## 背景与问题

现状（决策前）：「Controller 源 = API 契约唯一事实源」只落了两类机械判据，不足以阻断全部契约漂移：

1. **方法级漂移不可判定**：`scripts/check_api_doc_drift.sh` 既有 GHOST/COVERAGE/STALE 三维只比对「路径」，不比对 **HTTP 方法**。文档把 `POST /api/v1/ai/diagnosis` 误写成 `GET`（或反之）时，路径仍在 manifest 中 → GHOST/COVERAGE 均绿，方法错配漏检。
2. **网关路由与后端端点无一致性判据**：`aiot-gateway/src/main/resources/application.yml` 的 `predicates: - Path=/api/v1/xxx/**` 与 `scripts/lib/api_endpoints.json`（manifest）之间无任何机械比对，导致三类缺陷不可判定：
   - **路由死区（DEAD_ROUTE）**：网关存在 `/api/...` 谓词段，但其下无任何 manifest 端点 → 恒 404（有路由无端点的空壳路由）。
   - **端点未路由（UNROUTED）**：manifest 中非内部端点无任何谓词前缀命中 → 后端有端点但网关不可达。
   - **内部接口被路由（INTERNAL_EXPOSED）**：`/api/v1/internal/**`（安全边界，须走 `X-Internal-Token` + 直连）被任一网关谓词命中 → 内部接口对外暴露。

不决策的代价：契约「文档↔代码」的方法级错配与「网关↔后端」的路由错配均无机械守护，属「纸面约定」，回归靠人工评审。

证据引用：`scripts/check_api_doc_drift.sh`（旧四维无 METHOD）、`scripts/lib/api_endpoints.json`（manifest，由 `scripts/gen_api_manifest.py` 从 Controller 源派生）、`aiot-gateway/src/main/resources/application.yml`（`spring.cloud.gateway.routes[].predicates`）。

## 决策

**把上述两类契约漂移固化为「可阻断谓词」，阈值/路径/allowlist 全部下沉 SSOT（`.trae/governance/gates.json`），脚本只读 SSOT、禁硬编码：**

- **G-CONTRACT（扩 METHOD 维）**：`scripts/check_api_doc_drift.sh` 新增 `METHOD` 维——解析文档形如 `| <METHOD> | \`/path\` |` 的表格行，与 manifest 的 `(http_method, path)` 比对，不一致 → 判 `METHOD_MISMATCH` → `rc=1`；`method_allowlist` 豁免、`method_dim_enabled` 可关停。含 `*` 通配与未匹配 path 交由既有 GHOST 维，避免重复判定。
- **G-ROUTE（新门禁）**：新增 `scripts/check_api_route_coverage.sh`，三维判据：
  - `UNROUTED`：manifest 非内部端点无谓词 base 命中（base = 谓词段去 `/**` 前缀化）→ `rc=1`，`unrouted_allowlist` 豁免（当前含 `/api/v1/mqtt/**`：mqtt-adapter 为设备入站通道，鉴权后直连，有意不经网关对外路由）。
  - `DEAD_ROUTE`：`/api/` 起头的谓词段其下无任何 manifest 端点 → `rc=1`，`dead_route_allowlist` 豁免（当前含 `/api/v1/auth/**`：历史遗留谓词，保留待登录端点落地）。
  - `INTERNAL_EXPOSED`：`internal_prefix`（`/api/v1/internal/`）被任一谓词 base 命中 → `rc=1`（安全边界零豁免）。
- **SSOT 落位**：口径新增 `gates.json → drift.api_route`（含 gateway_config/manifest/internal_prefix/两 allowlist），`drift.api_doc` 增 `method_dim_enabled`/`method_allowlist`；并在 `governance_dimensions.dimensions[]` 登记 `api_route` 维度（`negative_test.runnable=true`，由元门禁实跑否证）。
- **CI 接线**：两条判据并入 `.github/workflows/ci-cd.yml` 的 `doc-code-drift-guard` job 阻断。

## 备选方案

| 方案 | 说明 | 成本 | 风险 | 结论 |
|---|---|---|---|---|
| A（采纳） | 谓词化三维/方法维门禁 + SSOT 承载 allowlist + 元门禁否证 | 低 | allowlist 须带原因、防成为永久豁免；已落 `_allowlist_reason` | 采纳：缺陷可机读、可阻断、可否证 |
| B | 仅新增「脚本存在性」检查（有脚本即算达标） | 极低 | 空壳门禁刷分（exit 0 即绿），无实际守护 | 否决：违背 GATE-FIRST「谓词+门禁+度量」三件套 |
| C | 在 `application.yml` 加注释手工维护「路由↔端点」映射表 | 低 | 手工同步必漂移，无机械守护 | 否决：无传感器/比较器，等于无门禁 |
| D | 把方法维并入 GHOST 维（不单列维度） | 低 | 与路径维语义耦合，命中口径打架、难定位 | 否决：方法错配需独立可判定维度 |

## 影响面

| 维度 | 影响 | 需同步项 |
|---|---|---|
| 表结构 | 无 | `aiot-db-migrator` Flyway（本次无变更） |
| 服务职责 | 无 | `.trae/knowledge/architecture-map.md` §1 + `scripts/lib/services.json`（本次无变更） |
| 路由/接口 | **新增一致性判据**；不改网关路由本身（`aiot-gateway/.../application.yml` 未改动） | Gateway `application.yml` 谓词 ↔ `scripts/lib/api_endpoints.json`（经 `check_api_route_coverage.sh` 双向比对） |
| 事件/DTO | 无 | `edge/contracts/*.schema.json`（本次无变更） |
| 前端 | 无 | `aiot-admin-web/src/**`（本次无变更） |
| 治理资产 | 新增门禁脚本 1 个 + METHOD 维 + SSOT 段 + CI 步骤 + 元门禁注入口 | `.trae/governance/gates.json` + `scripts/check_gate_selftest.sh` + `.github/workflows/ci-cd.yml` |

**后果（Consequences）**：
- 正：方法错配（G-CONTRACT）、路由死区/端点未路由/内部接口暴露（G-ROUTE）四类缺陷从「人工评审」降为「CI 可阻断谓词」；SSOT 单源、脚本零硬编码。
- 负：新增 allowlist 需维护并附原因；`application.yml` 路由变更须同步刷新 manifest，否则门禁阻断（属预期强约束）。

## 落地子任务拆分

1. 新增 `scripts/check_api_route_coverage.sh`（三维 UNROUTED/DEAD_ROUTE/INTERNAL_EXPOSED，读 `gates.json → drift.api_route`）。验收：`bash scripts/check_api_route_coverage.sh` rc=0；临时移除 `dead_route_allowlist` 的 `/api/v1/auth/**` → rc=1（否证有效）。
2. `scripts/check_api_doc_drift.sh` 增 `METHOD` 维（读 `drift.api_doc`）。验收：`bash scripts/check_api_doc_drift.sh` rc=0；注入方法错配 → rc=1。
3. SSOT + 元门禁 + CI 接线：`gates.json` 新增 `drift.api_route` 与 `api_route` 维度；`check_gate_selftest.sh` 增 `api_route` 注入口；`ci-cd.yml` 增步骤。验收：`bash scripts/check_gate_selftest.sh` rc=0。

## 回滚策略

- 关停方法维：`gates.json → drift.api_doc.method_dim_enabled=false`（METHOD 维整体旁路，其余三维不变）。
- 关停路由门禁：从 `ci-cd.yml` 的 `doc-code-drift-guard` 移除 `check_api_route_coverage.sh` 步骤（脚本保留，SSOT 段保留）。
- 无数据/迁移回滚面：本决策不引入表结构或运行时行为变更，纯治理判据，回退即移除对应步骤/维度，无生产副作用。

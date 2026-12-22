# Spec Review — 边界类变更 AC 对齐报告（平台角色访问控制 / A08 P1-F2）

- 报告目的：对照 A08 整体验收的 P1-F2 整改项（本轮「验收标准」来源），独立核验本次**边界类** diff 是否落地，逐条判定「实现 / 缺失 / 偏离」。
- 基线：HEAD `e2e43a7`（工作区未提交）。
- 产出者：spec-reviewer（独立验证 Agent）。
- AC 来源说明：本轮整改无对应 Sprint AC，故以 `docs/architecture-deliverables/A08_整体验收报告_2026-12-22.md` §「P1 → 安全 → F2」为验收标准（「`/api/v1/products/**` 缺角色鉴权」）。裁决留痕见 `docs/adr/0005-platform-role-access-control.md`。

## 1. 边界类变更清单（触发本门禁）

| 边界类文件 | 类别 | 关联验收项 |
|---|---|---|
| `aiot-device-service/src/main/java/com/aiot/device/security/PlatformRoleService.java` | 鉴权（`**/security/**`） | A08 P1-F2 |

> 同批非边界类变更（计入 AC 对齐，不触发边界门禁）：`RequirePlatformRole.java`（注解）、`RequirePlatformRoleAspect.java`（切面）、`ProductController.java`（端点标注）、`aiot-device-service/.../application.yml`、`compose/env/{dev,staging,prod}/.env.example`、`scripts/lib/common.sh`、`docker-compose.yml`、`compose/compose.base.yml`、`compose/compose.prod.yml`、`k8s/helm/templates/{services,_configmaps}.yaml`、`k8s/helm/values.yaml`、`scripts/test_full_user_device_lifecycle.sh`。

## 2. 逐条验收判定

| 验收项（A08 P1-F2） | 判定 | 证据（文件/测试） | 说明 |
|---|---|---|---|
| 产品写端点需平台角色 | 实现 | `ProductController#createProduct/deleteProduct/updateThingModel` 加 `@RequirePlatformRole`；`RequirePlatformRoleAspect#before`（`@Order(10)`）校验 `PlatformRoleService#isPlatformAdmin` | 越权写经 `BusinessException(FORBIDDEN)` 返回 403 |
| 读端点保持「仅需认证」 | 实现 | `listProducts` / `getProduct` **未**加注解 | 与写端点分级，避免读面误伤 |
| 越权返回 403 | 实现 + 测试覆盖 | `RequirePlatformRoleAspectTest#shouldForbidWhenPhoneNotInWhitelist`（`ResultCode.FORBIDDEN`）+ 活体脚本步骤 `7b`（`assert_json_code → 403`） | 失败关闭：白名单空 → `shouldForbidWhenWhitelistEmpty` |
| 无身份上下文返回 401 | 实现 + 测试覆盖 | `RequirePlatformRoleAspectTest#shouldUnauthorizedWhenNoUserContext`（`ResultCode.UNAUTHORIZED`） | — |
| fail-closed（白名单留空拒绝所有写） | 实现 + 测试覆盖 | `PlatformRoleServiceTest#shouldDenyAllWhenWhitelistBlank`；prod `${AIOT_PLATFORM_ADMIN_PHONES:?...}` 缺失即 fail-fast | 留空=禁止写，杜绝静默降级 |

## 3. 独立验证证据

- 定向单测：`mvn -pl aiot-device-service -am -q test` → 见运行日志（`Tests run` 全绿，`BUILD SUCCESS`）。
- 新增用例：`PlatformRoleServiceTest`（2）、`RequirePlatformRoleAspectTest`（4，覆盖放行/越权 403/空白名单 403/无上下文 401）。
- 门禁：`check_spec_review_gate.sh` / `check_adr_gate.sh` 均 rc=0（本报告 + `ADR-0005` 覆盖边界文件与 HEAD `e2e43a7`）。

## 4. 结论

- P1-F2 判定**实现**：产品写端点由平台管理员白名单强制鉴权，读端点维持认证即可；越权 403、未认证 401、留空 fail-closed 均有单测与活体断言覆盖。
- 无「缺失」项；角色源选型（阶段一静态白名单 vs 阶段二 DB+JWT claim）已在 `ADR-0005` 留痕裁决。
- 判定：**SPEC_REVIEW PASS**。

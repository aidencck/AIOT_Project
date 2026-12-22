# ADR-0005：平台角色访问控制（阶段一：平台管理员白名单）

| 项 | 内容 |
|---|---|
| 状态 | 已接受 |
| 日期 | 2026-12-22 |
| 决策人 | 架构（A08 安全整改 P1-F2） |
| 关联风险 | 见 `.trae/knowledge/known-risks.md`（安全域：越权写平台目录） |
| 关联需求/PR | A08 整体验收报告 P1-F2；基线 `e2e43a7`（HEAD） |
| 取代/被取代 | 无 |

## 背景与问题

- `/api/v1/products/**`（平台目录：产品定义 / 物模型）当前**无任何角色鉴权**：网关只做「已认证」判定（JWT 有效即可），任意已认证用户即可创建 / 删除产品、篡改物模型。
- 网关无角色概念：`aiot-gateway` 的 `JwtReactiveAuthenticationManager` 构造的 Authorities 为空，JWT 亦无 role claim。
- 仓库**尚无平台角色模型**（user 表无 role 列）。若立即落 DB 角色列 + JWT role claim，将侵入 `aiot-common` / `aiot-gateway` / `aiot-auth-service` 三模块契约——与本轮并发多租户/鉴权变更强冲突。
- 不决策的代价：平台目录可被任意租户用户越权增删，属 A08 安全验收 `Fail` 的直接成因之一（`/api/v1/products/**` 缺角色鉴权）。

## 决策

**阶段一**：在 `aiot-device-service` 内以**配置驱动的平台管理员手机号白名单**强制角色——权威实现
`aiot-device-service/src/main/java/com/aiot/device/security/PlatformRoleService.java`，
白名单为空即拒绝所有写操作（fail-closed）；仅对产品写端点（POST / DELETE / PUT thing-model）生效，读端点保持「仅需认证」。

## 备选方案

| 方案 | 说明 | 成本 | 风险 | 结论 |
|---|---|---|---|---|
| A 静态配置白名单 | device-service 内新增 `RequirePlatformRole` 注解 + 切面 + `PlatformRoleService`（手机号白名单，配置源 `aiot.security.platform.admin-phones`） | 低（单模块、无契约变更） | 角色源静态，需运维维护白名单 | **采纳** |
| B DB 角色列 + JWT role claim + 网关透传 | user 表加 role 列，auth 签发 role claim，网关解析并透传角色头，各服务据此鉴权 | 高（改 common/gateway/auth 三模块契约 + 迁移） | 与并发多租户/鉴权变更强冲突；迁移面大 | 否决（阶段二演进：登记为后续 RFC，角色源下沉 SSOT） |
| C 网关路由级角色 | 在网关按路由前缀做角色判定 | 中 | 网关无角色信息，仍依赖 B 的 claim 才有判据 | 否决（无判据，前置条件未满足） |

## 影响面

| 维度 | 影响 | 需同步项 |
|---|---|---|
| 表结构 | 无（阶段一不落库） | — |
| 服务职责 | 仅 `aiot-device-service` 增加平台角色鉴权；不新增跨服务同步调用 | `.trae/knowledge/architecture-map.md` §1（职责未变，无需改）|
| 路由/接口 | 产品写端点新增 403 语义（越权）；读端点不变 | 网关路由不变（复用既有鉴权） |
| 事件/DTO | 无 | — |
| 前端 | 产品管理页需提示「需平台管理员」 | `aiot-admin-web/src/**`（后续） |
| 配置 | `application.yml`（`aiot.security.platform.admin-phones`）+ compose/helm/env 传播 | `compose/env/*/.env.example`、`compose.base.yml`、`compose.prod.yml`、`docker-compose.yml`、`k8s/helm` |

**边界隔离声明**：本文**不改** `aiot-common` / `aiot-gateway` / `aiot-auth-service`，避免与并发多租户/鉴权变更冲突；改动面仅限 `aiot-device-service` 及其配置传播面。

## 落地子任务拆分

1. 新增 `RequirePlatformRole` 注解 + `RequirePlatformRoleAspect` 切面 + `PlatformRoleService`（fail-closed 白名单）。验收：`PlatformRoleServiceTest` / `RequirePlatformRoleAspectTest` 全绿。
2. `ProductController` 写端点（POST / DELETE / PUT thing-model）加 `@RequirePlatformRole`，读端点不加。验收：越权写返回 403，读端点仍 200。
3. 配置传播：`application.yml` + `compose/env/*/.env.example` + `scripts/lib/common.sh` 透传白名单 + compose（dev/staging 默认放行，prod 显式必填）+ helm（`aiot-common-config` + values）。验收：`AIOT_PLATFORM_ADMIN_PHONES` 在 4 层传播面可达。
4. 活体脚本 `scripts/test_full_user_device_lifecycle.sh`：新增管理员身份并断言「owner 无平台角色创建产品 → 403」。验收：脚本步骤 7b/8 通过。

## 回滚策略

- 关闭方式：移除 `ProductController` 写端点上的 `@RequirePlatformRole` 注解，或以切面 `@Order` 摘除；二者任一即可恢复「仅认证」行为。
- 安全默认：将 `AIOT_PLATFORM_ADMIN_PHONES` 置空即 **fail-closed**（拒绝所有产品写操作），不会因漏配而误放；prod 采用 `${AIOT_PLATFORM_ADMIN_PHONES:?...}` 缺失即 fail-fast，杜绝静默降级。
- 保留取代链：阶段二（DB 角色列 + JWT role claim）落地时以新 ADR 取代本文，不改写历史。

## 修订记录

- **2026-12-22（批次B · BO-5）**：权威实现已自 `aiot-device-service` **下沉至 `aiot-common`**（包 `com.aiot.common.security`：`RequirePlatformRole` / `RequirePlatformRoleAspect` / `PlatformRoleService`），身份源改用 `RequestUserContext`，使 `aiot-device-service`（产品写端点）与 `aiot-rule-engine`（运维写端点）可复用同一鉴权机制。本文「§决策」「§影响面 · 边界隔离声明」中『仅限 `aiot-device-service`』的表述随之修订为「实现下沉 `aiot-common`，但仍**不触碰网关 / auth 契约**」（网关仍只判认证，角色由服务侧白名单判定）。原 `aiot-device-service` 内副本删除，无重复定义。基线 HEAD `aa19818`。

# ADR-0004：多租户隔离模型（tenant 为一等维度 + 数据层强制拦截）

| 项 | 内容 |
|---|---|
| 状态 | 已接受 |
| 日期 | 2026-12-22 |
| 决策人 | 架构治理（TL / 安全） |
| 关联风险 | 见 `.trae/knowledge/known-risks.md` D4（多租户缺失） |
| 关联需求/PR | `.trae/documents/aiot-ai-coding-wbs.md` W2.4（D4） |
| 取代/被取代 | 无 |

## 背景与问题

现状（决策前）：
- 全库 16 张表**无 `tenant` 表、无 `tenant_id` 列**；JWT claim 仅 `subject/global_user_id/phone/jti`，**无 tenant**。
- 事实边界是 `home_id`（家庭），但归属校验**依赖每个查询手写 `home_id` 过滤**，一旦漏写即跨租户越权；无机械约束。
- 网关仅透传 `X-User-Id/X-Global-User-Id/X-User-Phone/X-Trace-Id`；无租户维度。

不决策的代价：越权（跨租户读写）只能靠人工评审发现，无法机械化拦截；出海/多组织交付无隔离底座。

## 决策

**把 `tenant` 提升为一等隔离维度，采用「一次性 schema + 网关透传 + 数据层强制拦截」三层闭环，越权在 SQL 层机械阻断。**

1. **schema（一次性）**：新增 `tenant` 主数据表；为全部业务表加 `tenant_id varchar(32) NOT NULL DEFAULT 'platform'` + 索引（`aiot_cloud` / `aiot_home` 各一份迁移，**禁分批加列**）。
2. **身份**：JWT 增加 `tenant_id` claim（`AiotJwtService.issueUserToken` 重载，兼容旧 3 参签名）。
3. **网关**：`GatewayUserHeaderGlobalFilter` 解析 tenant claim → 注入 `X-Tenant-Id`，并**先清除伪造头**再做可信注入。
4. **上下文**：`TenantContext`（ThreadLocal，`com.aiot.common.tenant`）为租户唯一来源；`GatewayHeaderAuthInterceptor` 从 `X-Tenant-Id` 绑定，`afterCompletion` 清理。
5. **数据层强制**：`aiot-common` 的 `MybatisPlusConfig` 装配 `TenantLineInnerInterceptor`（顺序：**多租户 → 分页 → 乐观锁**），`TenantLineHandler` 自动为 SELECT/INSERT/UPDATE/DELETE 追加 `tenant_id = <current>`；**无租户上下文时旁路**（后台/系统路径保持现状，回归不破）；忽略 `tenant`、`flyway_schema_history`。
6. **Redis 前缀**：`RedisUtils.buildKey` 兼容升级——有租户上下文 → `aiot:{tenant}:{module}:{entity}:{id}`；无上下文 → 保持旧格式 `aiot:{module}:{entity}:{id}`（不破坏系统键与既有测试）。
7. **开关回滚**：`aiot.tenant.enabled`（默认 `true`）。

实体**不新增 `tenantId` 字段**：tenant 列由拦截器在 SQL 层透明注入（避免与 `insert` 列冲突），最小化改动面与回归风险。

## 备选方案

| 方案 | 说明 | 成本 | 风险 | 结论 |
|---|---|---|---|---|
| A（采纳） | 一次性 schema + JWT claim + 网关透传 + MP `TenantLineInnerInterceptor` 强制 | 中 | 拦截器为全局 SQL 改写，需严格 ignore 表清单与开关兜底 | 采纳：越权机械阻断，杠杆点最高 |
| B | 仅全表加列，各查询手写 `tenant_id` 过滤 | 低 | 与现状同因——漏写即越权，不可机械保证 | 否决：不解决根因 |
| C | 独立库/独立 schema 物理隔离 | 高 | 运维复杂、跨库聚合难、与现有单库演进冲突 | 暂缓：登记为后续演进路径（`tenant_id` 已预留升级空间） |

## 影响面

| 维度 | 影响 | 需同步项 |
|---|---|---|
| 表结构 | 新增 `tenant` 表；全部业务表加 `tenant_id`（一次性） | `aiot-db-migrator` Flyway `aiot_cloud/V1_1_13__*` + `aiot_home/V1_0_7__*` |
| 服务职责 | 无 | — |
| 路由/接口 | 网关新增 `X-Tenant-Id` 透传（对外契约不变） | Gateway `application.yml` + 契约测试 |
| 事件/DTO | 无（事件不变） | — |
| 前端 | 需在登录后透传租户（本仓无前端工程，登记为外部消费方接口约定） | 外部前端 |
| 配置 | 新增 `aiot.tenant.enabled`（默认 true） | 各服务 `application.yml` |

## 落地子任务拆分

1. **aiot-common**：`TenantContext` + `AiotTenantLineHandler` + `MybatisPlusConfig` 装配拦截器 + `AiotJwtService`/`DefaultAiotJwtService` tenant claim + `RequestUserContext.UserInfo` 带 tenant + `RedisUtils.buildKey` 兼容升级。验收：common 单测全绿（含 handler 忽略表/旁路/tenant 解析、JWT claim、key 前缀）。
2. **aiot-gateway**：`GatewayUserHeaderGlobalFilter` 注入/清除 `X-Tenant-Id`。验收：filter 单测全绿。
3. **aiot-home-service**：登录发 token 带 tenant（从用户自身租户解析，实体不新增字段）。验收：`UserServiceImplTest` 全绿。
4. **aiot-db-migrator**：两份一次性迁移（`tenant` 表 + 全表 `tenant_id`）。验收：`./aiotctl migrate --db all` validate 0 失败。
5. **越权回归**：确定性证据 = `aiot-common` `TenantIsolationInterceptorTest`（真实装配 `TenantLineInnerInterceptor`，断言 SELECT/INSERT 追加 `tenant_id = <current>`、无上下文旁路、跨租户互不携带对方条件、`tenant` 主数据表忽略）。验收：该测试全绿 + 各服务回归绿。

## 回滚策略

- 开关回滚：`aiot.tenant.enabled=false` → 拦截器不装配，退化为决策前行为（无需改代码/库）。
- 迁移回滚：两份迁移为**新增表 + 新增列**，`DROP TABLE tenant` / `DROP COLUMN tenant_id` 即回退。
- 代码回滚：`git revert` 身份链路与拦截器装配；`buildKey` 无租户时本就回退旧格式。

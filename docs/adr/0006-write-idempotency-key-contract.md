# ADR-0006：统一写幂等（Idempotency-Key）契约

| 项 | 内容 |
|---|---|
| 状态 | 已接受 |
| 日期 | 2026-12-22 |
| 决策人 | TL / 架构（API 数据面） |
| 关联风险 | 见 `.trae/knowledge/known-risks.md`（重复提交 / 写接口非幂等类结构缺口） |
| 关联需求/PR | 任务卡 T-API-6「统一写幂等（Idempotency-Key）」 |
| 取代/被取代 | 无 |

## 背景与问题

现状（决策前）：各业务服务（device/home/rule）的写接口（POST/PUT/PATCH/DELETE）在网络重试、
用户重复点击、网关重发等场景下会被重复执行，缺少统一的写幂等入口。既有幂等口径仅覆盖局部：
`RuleLifecycleService` 用 `setIfAbsent` + TTL 1800s 做「规则执行」幂等（key 形如
`aiot:rule:exec:idempotency:{ruleId}:{eventId}`），无跨服务的通用写幂等契约。

不决策的代价：同一「创建/更新」请求重放将导致重复资源或非预期的状态覆盖，无法满足「恰好一次」
写语义；且每新增一个写接口就需各自造轮子，口径分裂、无法机械验收。

可用底座：`aiot-common` 已具备 servlet 依赖（`spring-boot-starter-web`）与
`com.aiot.common.config.RedisUtils`（`buildKey` 租户感知 / `setIfAbsentString` 原子 SETNX /
`releaseIfHeld` Lua 原子释放），存量 servlet 过滤器范式为
`aiot-common/src/main/java/com/aiot/common/config/TraceIdFilter.java`（`@Component` +
`extends OncePerRequestFilter` + `@Order(Ordered.HIGHEST_PRECEDENCE)`）。

## 决策

**在 `aiot-common` 落一个全局 servlet 过滤器
`aiot-common/src/main/java/com/aiot/common/idempotency/IdempotencyKeyFilter.java`
实现统一写幂等：以「客户端携带 `Idempotency-Key` 头」为显式开关，写方法下用 Redis SETNX 原子占用键，
重复请求直接 409 + 业务码 40902，链路不执行；未携带键 / 非写方法 100% 透传，保证向后兼容。**

- 触发条件：`aiot.idempotency.enabled=true` ∧ 方法 ∈ {POST,PUT,PATCH,DELETE} ∧ `Idempotency-Key` 非空白。
- 键：`RedisUtils.buildKey("api","idem",<headerValue>)` → `aiot:api:idem:{key}`（有租户上下文时
  `aiot:{tenant}:api:idem:{key}`），TTL 默认 1800s（`aiot.idempotency.ttl-seconds`）。
- 命中重复（`setIfAbsentString` 返回 false）→ HTTP 409 + `Content-Type: application/json;charset=UTF-8`，
  body=`Result.fail(ResultCode.IDEMPOTENT_REPLAY)`（业务码 40902），不进入链路。
- 占用成功 → 执行链路；链路抛异常或响应 ≥500 → `releaseIfHeld(redisKey,"1")` 释放键（允许安全重试）；
  正常 2xx/4xx 完成则保留键至 TTL 到期。
- 新增业务码 `IDEMPOTENT_REPLAY(40902, "重复请求：幂等键已被处理")`（5 位唯一，`docs/api_error_codes.md` 同步投影）。

## 备选方案

| 方案 | 说明 | 成本 | 风险 | 结论 |
|---|---|---|---|---|
| A（采纳） | `aiot-common` 全局 servlet 过滤器 + 客户端显式 `Idempotency-Key` 头 + Redis SETNX | 中 | 需要客户端协同携带头（未携带则退化为无幂等，故 100% 向后兼容） | 采纳：单点落地、跨服务统一、显式开关不破坏存量调用 |
| B | 每个 Controller 内手写幂等（AOP 注解或逐接口判断） | 高 | 口径分裂、易漏、无法机械全局验收 | 否决：与「统一写幂等」目标相悖，维护成本随接口数线性增长 |
| C | 网关（WebFlux）层统一拦截 | 中 | 网关仅做路由鉴权，写幂等需感知业务键语义；且网关不扫描 `com.aiot.common`，无法复用 servlet 过滤器 | 否决：职责错位，且需在 WebFlux 重写一套等价逻辑 |

## 影响面

| 维度 | 影响 | 需同步项 |
|---|---|---|
| 表结构 | 无 | — |
| 服务职责 | 无（`aiot-common` 内新增通用组件，经 `@ComponentScan("com.aiot.common")` 自动装配） | `.trae/knowledge/architecture-map.md` §1 + `scripts/lib/services.json`（本次无变更） |
| 路由/接口 | 新增可选请求头 `Idempotency-Key`；写接口重复请求新增 409 / 业务码 40902 返回态（仅当客户端携带该头时） | Gateway `application.yml`（透传头，无需改）+ 前端 `api/*.ts`（写入方可选携带）+ 契约测试 |
| 事件/DTO | 无 | — |
| 前端 | 新增可选能力：前端写请求可携带 `Idempotency-Key` 获得防重 | `aiot-admin-web/src/**`（可选增强） |

## 落地子任务拆分

1. `IdempotencyKeyFilter`（`@Component` + `@Order(HIGHEST_PRECEDENCE+10)`，构造注入 `RedisUtils` /
   `ObjectMapper`，`@Value` 三配置项）。验收：`IdempotencyKeyFilterTest` 全绿（AC-1~AC-7，8 用例）。
2. `ResultCode.IDEMPOTENT_REPLAY(40902)` + `docs/api_error_codes.md` 同步投影；补齐
   `GlobalExceptionHandler.resolveHttpStatus` 穷尽 switch 的 `IDEMPOTENT_REPLAY -> HttpStatus.CONFLICT` 分支。
   验收：`aiot-common` 编译通过、`ResultCodeSpecTest` 全绿。
3. 边界类留痕：本 ADR + `.trae/reports/spec-review-write-idempotency.md`。验收：`check_adr_gate.sh` /
   `check_spec_review_gate.sh` rc=0。

## 回滚策略

- 配置回滚（首选）：置 `aiot.idempotency.enabled=false` → 过滤器全透传，行为等价于未引入（无需发版）。
- 代码回滚：回退 `IdempotencyKeyFilter.java`、`ResultCode` 的 `IDEMPOTENT_REPLAY` 常量、
  `GlobalExceptionHandler` 对应 switch 分支与 `docs/api_error_codes.md` 行（保留取代链：本 ADR 标记为「已废弃」）。
- 数据回滚：Redis 幂等键为临时态，TTL 到期自动失效，无需清理。

# ADR-0011：内部接口鉴权边界闭环（单源实现 + 越权否证）

| 项 | 内容 |
|---|---|
| 状态 | 已接受 |
| 日期 | 2026-12-22 |
| 决策人 | TL / 架构（API 数据面） |
| 关联风险 | 见 `.trae/knowledge/known-risks.md`（内部接口鉴权口径分裂 / 越权类结构缺口） |
| 关联需求/PR | 任务卡 T-API-8「内部接口鉴权边界闭环 + 越权否证」 |
| 取代/被取代 | 无（本 ADR 原编号误用 0007，与 `0007-data-plane-freeze.md` 重号，现更正为 0011） |

## 背景与问题

决策前，内部接口鉴权**三轨并存**、口径不一致，且两服务无统一拦截器兜底：

- **轨道 A（拦截器）**：`aiot-common/src/main/java/com/aiot/common/security/GatewayHeaderAuthInterceptor.java`
  的 `validateInternalToken`，判据为 `request.getRequestURI().startsWith("/api/v1/internal/")`，
  仅用 `MessageDigest.isEqual` 常数时间比对，**无 token 最小长度校验、无配置缺失 fail-fast**。
- **轨道 B（servlet Filter）**：`aiot-auth-service/src/main/java/com/aiot/auth/config/InternalTokenAuthFilter.java`，
  用 `AntPathMatcher` 匹配 `/api/v1/internal/**`，`@PostConstruct` 强制 `MIN_TOKEN_LENGTH=24`。
- **轨道 C（方法内内联校验）**：`aiot-data-parser/src/main/java/com/aiot/data/knowledge/controller/InternalKnowledgeController.java`（4 端点）、
  `aiot-data-parser/src/main/java/com/aiot/data/controller/InternalParserController.java`（1 端点）、
  `aiot-mqtt-adapter/src/main/java/com/aiot/mqtt/controller/MqttIngressController.java`（1 端点）
  各自 `@Value("${aiot.internal.token:}")` + `InternalTokenUtils.matches(...)`。

叠加结构性缺口：`aiot-data-parser` 与 `aiot-mqtt-adapter` **无任何 `WebMvcConfig`**，即未注册统一拦截器，
其内部端点仅靠轨道 C 内联校验兜底；且 `/api/v1/mqtt/**` 不在网关任何路由谓词内，属**内部入站**路径。

不决策的代价：①同一「token 最小长度」阈值在两处各写 `24`，口径分裂；②轨道 A 缺 fail-fast，
配置缺失时对内部接口的拒绝语义弱于轨道 B；③内联校验随控制器数量线性增长、易漏；④无越权否证测试，
无法机械验收「无 token 一律 401」。

## 决策

**以 `aiot-common` 为内部鉴权唯一实现（SSOT），消除三轨口径分裂，并以越权否证测试守护边界。**

1. **令牌口径单源**：在 `aiot-common/src/main/java/com/aiot/common/security/InternalTokenUtils.java`
   定义 `public static final int MIN_TOKEN_LENGTH = 24` 与 `isConfigured(token)`；`GatewayHeaderAuthInterceptor`
   与 `InternalTokenAuthFilter` 均复用，禁止两处各写 `24`。
2. **轨道 A fail-closed**：`GatewayHeaderAuthInterceptor.validateInternalToken` 在「token 配置缺失/空白或长度 < 阈值」
   或「请求令牌不匹配」时**一律抛 `BusinessException(ResultCode.UNAUTHORIZED, ...)`**（与轨道 B 语义对齐）。
3. **内部路径判定可覆写**：在 `GatewayHeaderAuthInterceptor` 抽出
   `protected boolean isInternalPath(String uri)`，默认 `uri.startsWith("/api/v1/internal/")`；
   需要把自有内部前缀纳入校验的子类覆写之。
4. **mqtt-adapter 收口**：新增 `aiot-mqtt-adapter/src/main/java/com/aiot/mqtt/config/AuthInterceptor.java`
   （`extends GatewayHeaderAuthInterceptor`，覆写 `isInternalPath` 追加 `/api/v1/mqtt/`）
   与 `aiot-mqtt-adapter/src/main/java/com/aiot/mqtt/config/WebMvcConfig.java`（注册到 `/api/**`）；
   移除 `MqttIngressController` 的内联校验（含构造注入的 `internalToken` 字段）。
   **`/api/v1/mqtt/**` 不在网关路由内，属内部入站，必须仍要求 `X-Internal-Token`**。
5. **data-parser 收口**：新增 `aiot-data-parser/src/main/java/com/aiot/data/config/AuthInterceptor.java` 与
   `aiot-data-parser/src/main/java/com/aiot/data/config/WebMvcConfig.java`（注册 `/api/**`）；
   移除 `InternalKnowledgeController` / `InternalParserController` 的方法内内联校验（含私有 `verifyInternalToken`）。
6. **auth-service 保留 Filter 形态、逻辑单源**：`InternalTokenAuthFilter` 无 `WebMvcConfig`，
   保留 Filter 以覆盖 `/api/v1/internal/**`，但长度常量与匹配复用 `InternalTokenUtils`。
7. **越权否证**：在 mqtt-adapter / data-parser 各补切片测试断言「缺 token / 错误 token → 401，正确 token → 放行」；
   在 `aiot-common` 补 `isInternalPath` 默认与覆写行为测试。

## 备选方案

| 方案 | 说明 | 成本 | 风险 | 结论 |
|---|---|---|---|---|
| A（采纳） | `aiot-common` 单源 + 拦截器 `isInternalPath` 可覆写 + 各服务 `WebMvcConfig` 收口 | 中 | 需为 mqtt/data-parser 新增配置与拦截器 | 采纳：单点实现、可覆写不破坏其他服务、内联校验可机械清除 |
| B | 保留三轨，仅补测试 | 低 | 口径继续分裂（阈值两处），fail-fast 不一致，内联仍易漏 | 否决：与「边界闭环」目标相悖 |
| C | 全部改由网关（WebFlux）统一鉴权 | 高 | `/api/v1/mqtt/**` 不经网关（内部入站），网关层无法覆盖；且需在 WebFlux 重写 servlet 逻辑 | 否决：职责错位且覆盖不全 |

## 影响面

| 维度 | 影响 | 需同步项 |
|---|---|---|
| 表结构 | 无 | — |
| 服务职责 | 无（mqtt/data-parser 新增 `config` 包内拦截器与 WebMvcConfig，非职责变更） | `.trae/knowledge/architecture-map.md` §1 + `scripts/lib/services.json`（本次无变更） |
| 路由/接口 | 内部端点鉴权由拦截器统一承担，控制器签名去除 `X-Internal-Token` 形参；行为不变（无 token 仍 401） | Gateway `application.yml`（无需改）+ 契约测试 |
| 事件/DTO | 无 | — |
| 网关 | `/api/v1/internal/**` 不在任何路由谓词内（不可达），由新增网关测试显式守护 | `aiot-gateway/src/main/resources/application.yml` |

## 网关内部路径不可达（隐式约定的显式化）

`aiot-gateway/src/main/resources/application.yml` 共 5 条路由，路径集合为
`/api/v1/devices/**`、`/api/v1/ota/**`、`/api/v1/provision/**`、`/api/v1/products/**`、`/api/v1/admin-console/**`、
`/admin`、`/admin/**`、`/api/v1/emqx/**`、`/api/v1/auth/**`、`/api/v1/ai/**`、`/api/v1/admin/**`、
`/api/v1/ops/**`、`/api/v1/users/**`、`/api/v1/homes/**`、`/api/v1/rooms/**`。
**`/api/v1/internal/**` 不在任何谓词内**，故经网关不可达（即便是 `GatewayUserHeaderGlobalFilter`
对 `/api/v1/internal/` 前缀注入支付内部令牌的分支，也无路由可达，不构成可利用面）。

本次把「靠没配路由实现的隐式不可达」**升级为显式约束**：
`aiot-gateway/src/test/java/com/aiot/gateway/security/GatewayInternalPathRouteGuardTest.java`
解析网关路由 `Path=` 谓词，断言 `/api/v1/internal/**` 命中数为 0（新增内部路由谓词即测试失败）。
关于「路径穿越（如 `/api/v1/devices/../internal/...`）被路由到下游并携带注入 token」：**未复现**
（无任何谓词匹配 `/api/v1/internal/**`，且网关 `Path` 谓词按规范化路径匹配），
不臆断漏洞，仅以上述测试守护该约束。

## 落地子任务拆分

1. `InternalTokenUtils`（`MIN_TOKEN_LENGTH` + `isConfigured`）+ `GatewayHeaderAuthInterceptor`
   （fail-closed + `isInternalPath` 可覆写）。验收：`aiot-common` 单测全绿（含 `isInternalPath` 覆写测试）。
2. `InternalTokenAuthFilter` 复用 `InternalTokenUtils`（去重口径）。验收：`InternalTokenAuthFilterTest` 全绿。
3. mqtt-adapter / data-parser `AuthInterceptor` + `WebMvcConfig` 收口并移除内联校验。验收：各模块切片测试全绿。
4. 越权否证测试 + 网关路由护栏测试。验收：401/放行断言可执行。
5. 边界类留痕：本 ADR + `.trae/reports/spec-review-internal-auth-boundary.md`。验收：`check_adr_gate.sh` / `check_spec_review_gate.sh` rc=0。

## 回滚策略

- 代码回滚（首选，单服务粒度）：回退对应模块的 `AuthInterceptor` / `WebMvcConfig` / 控制器内联校验；
  回退 `GatewayHeaderAuthInterceptor`（`isInternalPath` 与 fail-closed）与 `InternalTokenUtils` 常量。
- 配置回滚：无新增开关；若需临时放宽，可将 `aiot.internal.token` 配至 ≥24 位（阈值不放宽则保持 fail-closed）。
- 数据回滚：无（纯代码/契约变更）。

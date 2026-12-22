# Spec Review — 边界类变更 AC 对齐报告（内部接口鉴权边界闭环 + 越权否证）

- 报告目的：对照任务卡 T-API-8「内部接口鉴权边界闭环 + 越权否证」的 AC-1~AC-7，独立核验本次**边界类** diff
  （命中 `gates.json → spec_review.boundary_globs`：`**/security/**`、`**/*Token*.java`、`**/*Auth*.java`、`**/auth/**`）
  是否落地，逐条判定「实现 / 缺失 / 偏离」。
- 基线：HEAD `aa19818`（工作区未提交）。
- 产出者：实现子 Agent（对照任务卡 AC 自验）。
- AC 来源说明：无对应 Sprint AC（`docs/sprints/*` 未覆盖内部鉴权边界闭环），故以本任务卡 T-API-8 的 AC-1~AC-7 为验收标准。
  裁决留痕见 `docs/adr/0011-internal-auth-boundary-single-source.md`。

## 1. 边界类变更清单（触发本门禁）

| 边界类文件 | 类别 | 关联验收项 |
|---|---|---|
| `aiot-common/src/main/java/com/aiot/common/security/InternalTokenUtils.java` | 安全（`**/security/**` + `**/*Token*.java`） | AC-1 / AC-2 |
| `aiot-common/src/main/java/com/aiot/common/security/GatewayHeaderAuthInterceptor.java` | 安全（`**/security/**`） | AC-1 / AC-5 |
| `aiot-common/src/test/java/com/aiot/common/security/GatewayHeaderAuthInterceptorInternalPathTest.java` | 安全（回归证据） | AC-5 |
| `aiot-auth-service/src/main/java/com/aiot/auth/config/InternalTokenAuthFilter.java` | 鉴权（`**/auth/**` + `**/*Token*.java`） | AC-2 |
| `aiot-mqtt-adapter/src/main/java/com/aiot/mqtt/config/AuthInterceptor.java` | 鉴权（`**/*Auth*.java`） | AC-3 / AC-5 |
| `aiot-mqtt-adapter/src/main/java/com/aiot/mqtt/config/WebMvcConfig.java` | 鉴权（拦截器注册） | AC-3 |
| `aiot-data-parser/src/main/java/com/aiot/data/config/AuthInterceptor.java` | 鉴权（`**/*Auth*.java`） | AC-4 / AC-5 |
| `aiot-data-parser/src/main/java/com/aiot/data/config/WebMvcConfig.java` | 鉴权（拦截器注册） | AC-4 |
| `aiot-gateway/src/test/java/com/aiot/gateway/security/GatewayInternalPathRouteGuardTest.java` | 安全（`**/security/**`） | AC-6 |

> 同批非边界类变更（计入 AC 对齐）：`aiot-mqtt-adapter/src/main/java/com/aiot/mqtt/controller/MqttIngressController.java`、
> `aiot-data-parser/src/main/java/com/aiot/data/controller/InternalParserController.java`、
> `aiot-data-parser/src/main/java/com/aiot/data/knowledge/controller/InternalKnowledgeController.java`（移除内联校验）。

## 2. 逐条 AC 判定表

| AC | 判定 | 证据（文件 / 行 / 测试名） |
|---|---|---|
| AC-1 `aiot-common` 为内部鉴权唯一实现；配置缺失/空或长度 < 阈值 fail-closed；阈值单源 | 实现 | `InternalTokenUtils.java:19`（`MIN_TOKEN_LENGTH=24`）、`:30`（`isConfigured`）；`GatewayHeaderAuthInterceptor.java:79-91`（`isInternalPath` + fail-closed `validateInternalToken`）。测试：`GatewayHeaderAuthInterceptorBranchTest#shouldRejectWhenConfiguredTokenShorterThanMinLength`（短配置 → UNAUTHORIZED）、`GatewayHeaderAuthInterceptorBranchTest#shouldRejectInternalRequestWhenConfiguredTokenIsMissing` |
| AC-2 auth-service Filter 复用单源匹配与长度常量，保留 `/api/v1/internal/**` 覆盖 | 实现 | `InternalTokenAuthFilter.java:36-46`（`@PostConstruct` 用 `InternalTokenUtils.isConfigured` / `MIN_TOKEN_LENGTH`，删除本地 `MIN_TOKEN_LENGTH=24`）；`doFilterInternal` 仍用 `AntPathMatcher` 匹配 `INTERNAL_PATH_PATTERN` 且 `InternalTokenUtils.matches(...)`。测试：`InternalTokenAuthFilterTest`（4 用例，含放行/缺失/错误/非内部路径透传） |
| AC-3 mqtt-adapter 新增 `WebMvcConfig`+`AuthInterceptor`（`/api/v1/mqtt/**` 纳入内部校验），移除控制器内联校验 | 实现 | `aiot-mqtt-adapter/src/main/java/com/aiot/mqtt/config/AuthInterceptor.java`（覆写 `isInternalPath` 追加 `/api/v1/mqtt/`）；`.../config/WebMvcConfig.java`（注册 `/api/**`）；`MqttIngressController.java` 已去 `internalToken` 字段/构造参数与 `verifyInternalToken`。测试：`MqttIngressControllerAuthTest`（3 用例） |
| AC-4 data-parser 新增 `WebMvcConfig`+`AuthInterceptor`，移除两控制器内联校验 | 实现 | `aiot-data-parser/src/main/java/com/aiot/data/config/AuthInterceptor.java`、`.../config/WebMvcConfig.java`（注册 `/api/**`）；`InternalKnowledgeController.java` / `InternalParserController.java` 已去内联 `verifyInternalToken` 与 `@RequestHeader X-Internal-Token`。测试：`InternalEndpointAuthTest`（5 用例） |
| AC-5 越权否证：缺/错 token → 401，正确 token → 放行；`isInternalPath` 覆写行为测试 | 实现 | mqtt：`MqttIngressControllerAuthTest#shouldRejectWhenInternalTokenMissing` / `#shouldRejectWhenInternalTokenWrong`（401 + `verify(service, never())`）/ `#shouldAllowWhenInternalTokenValid`（200）；data-parser：`InternalEndpointAuthTest`（parser/knowledge 各 401 + 放行）；aiot-common：`GatewayHeaderAuthInterceptorInternalPathTest`（默认只认 `/api/v1/internal/`、覆写认 `/api/v1/mqtt/`、覆写后缺 token 401 放行正确 token） |
| AC-6 网关 internal 注入收口：断言 `/api/v1/internal/**` 不经网关路由；ADR 记录隐式约定 | 实现 | `aiot-gateway/src/test/java/com/aiot/gateway/security/GatewayInternalPathRouteGuardTest.java`（解析 `application.yml` 路由 `Path=` 谓词，断言 `/api/v1/internal/**` 命中 0 + 反向健全性 `/api/v1/devices/123` 命中）；隐式约定见 `docs/adr/0011-internal-auth-boundary-single-source.md`「网关内部路径不可达」节 |
| AC-7 相关模块单测/切片全绿；治理门禁全绿 | 实现 | 见第 3、4 节（mvn 各模块 EXIT=0；7 条门禁 RC=0） |

## 3. 独立验证证据（真实 mvn 输出）

| 命令 | 退出码 | 关键计数 |
|---|---|---|
| `mvn -pl aiot-common -am -q test` | 0 | `GatewayHeaderAuthInterceptorTest` 6、`GatewayHeaderAuthInterceptorBranchTest` 5、`GatewayHeaderAuthInterceptorInternalPathTest` 3、`GatewayHeaderAuthInterceptorTenantTest` 3、`InternalTokenUtilsTest` 3（Failures=0/Errors=0） |
| `mvn -pl aiot-mqtt-adapter,aiot-data-parser,aiot-auth-service -am -q test` | 0 | mqtt：`MqttIngressControllerAuthTest` 3、`MqttIngressServiceImplTest` 8、`MqttArchitectureTest` 3；data-parser：`InternalEndpointAuthTest` 5、`DataParserServiceImplTest` 16、`KnowledgeSearchServiceImplTest` 2；auth：`InternalTokenAuthFilterTest` 4、`AuthArchitectureTest` 4、`AuthServiceImplTest` 6、`EmqxAuthControllerContractTest` 3、`SwaggerAnnotationRuleTest` 1、`SignUtilsTest` 2（全部 Failures=0/Errors=0） |
| `mvn -pl aiot-gateway -am -q test` | 0 | `GatewayInternalPathRouteGuardTest` 通过（AC-6 守护） |

- 说明：`aiot-common` 首次运行日志出现 JUnit 栈帧，为既有测试内**预期异常日志**，非构建失败；`EXIT=0` 已证明全绿。

## 4. 门禁结果（真实退出码）

| 门禁命令 | 退出码 |
|---|---|
| `bash scripts/check_adr_gate.sh` | 0 |
| `bash scripts/check_spec_review_gate.sh` | 0 |
| `bash scripts/check_vibe_gates.sh` | 0 |
| `bash scripts/check_code_doc_drift.sh` | 0 |
| `bash scripts/check_gate_first.sh` | 0 |
| `bash scripts/check_gate_selftest.sh` | 0 |
| `bash scripts/check_trae_baseline.sh` | 0 |

## 5. 结论

- AC-1 ~ AC-7 全部判定**实现**，无「缺失 / 偏离」项。
- 边界类变更（如 `aiot-common/src/main/java/com/aiot/common/security/GatewayHeaderAuthInterceptor.java`、
  `aiot-auth-service/src/main/java/com/aiot/auth/config/InternalTokenAuthFilter.java`）已有 AC 对齐报告 + ADR-0011 裁决留痕。
- `/api/v1/internal/**` 路径穿越**未复现**，由无路由谓词规避，并由 `GatewayInternalPathRouteGuardTest` 显式守护（见 ADR-0011）。
- 判定：**SPEC_REVIEW PASS**。

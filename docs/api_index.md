<!-- AIOT-GEN: api-index (source: scripts/lib/api_endpoints.json) -->

# API 端点索引（AIOT-GEN 派生，禁手改）

本索引由 `scripts/gen_api_manifest.py` 从各服务 Controller 源（`**/src/main/java/**/controller/*Controller.java`）派生，
是 API 契约的**全端点视图**，供 `scripts/check_api_doc_drift.sh` 做 COVERAGE=1.0 校验。修改 Controller 后须重跑生成器并同步本文件。

端点总数：**120**，服务数：**6**。

## aiot-auth-service（2）

| Method | Path | Controller |
| --- | --- | --- |
| POST | `/api/v1/emqx/auth` | `EmqxAuthController` |
| POST | `/api/v1/emqx/webhook` | `EmqxAuthController` |

## aiot-data-parser（5）

| Method | Path | Controller |
| --- | --- | --- |
| POST | `/api/v1/internal/knowledge/import-docs` | `InternalKnowledgeController` |
| POST | `/api/v1/internal/knowledge/rebuild` | `InternalKnowledgeController` |
| GET | `/api/v1/internal/knowledge/registry` | `InternalKnowledgeController` |
| POST | `/api/v1/internal/knowledge/search` | `InternalKnowledgeController` |
| POST | `/api/v1/internal/parser/messages` | `InternalParserController` |

## aiot-device-service（58）

| Method | Path | Controller |
| --- | --- | --- |
| GET | `/admin` | `AdminUiController` |
| GET | `/api/v1/admin-console/ai/evals/regression-gate` | `AdminConsoleController` |
| GET | `/api/v1/admin-console/ai/persistence/business-live-flow` | `AdminConsoleController` |
| GET | `/api/v1/admin-console/ai/persistence/history/detail` | `AdminConsoleController` |
| GET | `/api/v1/admin-console/ai/persistence/query` | `AdminConsoleController` |
| GET | `/api/v1/admin-console/devices/page` | `AdminConsoleController` |
| GET | `/api/v1/admin-console/latest-closure` | `AdminConsoleController` |
| GET | `/api/v1/admin-console/ota/tasks/page` | `AdminConsoleController` |
| GET | `/api/v1/admin-console/overview` | `AdminConsoleController` |
| GET | `/api/v1/admin-console/workbench` | `AdminConsoleController` |
| GET | `/api/v1/devices` | `DeviceController` |
| POST | `/api/v1/devices` | `DeviceController` |
| GET | `/api/v1/devices/page` | `DeviceController` |
| DELETE | `/api/v1/devices/{deviceId}` | `DeviceController` |
| GET | `/api/v1/devices/{deviceId}` | `DeviceController` |
| PUT | `/api/v1/devices/{deviceId}` | `DeviceController` |
| POST | `/api/v1/devices/{deviceId}/commands` | `DeviceCommandController` |
| GET | `/api/v1/devices/{deviceId}/commands/{commandId}` | `DeviceCommandController` |
| GET | `/api/v1/devices/{deviceId}/shadow` | `DeviceShadowController` |
| POST | `/api/v1/devices/{deviceId}/shadow/desired` | `DeviceShadowController` |
| POST | `/api/v1/devices/{deviceId}/shadow/reported` | `DeviceShadowController` |
| GET | `/api/v1/devices/{deviceId}/telemetry` | `DeviceTelemetryController` |
| GET | `/api/v1/internal/ai/devices/{deviceId}/context` | `InternalAiContextController` |
| GET | `/api/v1/internal/ai/devices/{deviceId}/runtime-context` | `InternalAiContextController` |
| POST | `/api/v1/internal/devices/commands/{commandId}/dispatched` | `InternalDeviceCommandController` |
| GET | `/api/v1/internal/devices/status/summary` | `InternalDeviceStatusSummaryController` |
| POST | `/api/v1/internal/devices/unbind/home/{homeId}` | `InternalDeviceCompensationController` |
| POST | `/api/v1/internal/devices/unbind/room/{roomId}` | `InternalDeviceCompensationController` |
| POST | `/api/v1/internal/devices/{deviceId}/status` | `InternalDeviceStatusController` |
| POST | `/api/v1/internal/ota/tasks/{taskId}/devices/{deviceId}/report` | `InternalOtaController` |
| POST | `/api/v1/internal/tenants/provision` | `InternalTenantController` |
| GET | `/api/v1/ota/firmware-packages` | `OtaController` |
| POST | `/api/v1/ota/firmware-packages` | `OtaController` |
| DELETE | `/api/v1/ota/firmware-packages/{packageId}` | `OtaController` |
| GET | `/api/v1/ota/tasks` | `OtaController` |
| POST | `/api/v1/ota/tasks` | `OtaController` |
| GET | `/api/v1/ota/tasks/{taskId}` | `OtaController` |
| POST | `/api/v1/ota/tasks/{taskId}/cancel` | `OtaController` |
| GET | `/api/v1/products` | `ProductController` |
| POST | `/api/v1/products` | `ProductController` |
| DELETE | `/api/v1/products/{productKey}` | `ProductController` |
| GET | `/api/v1/products/{productKey}` | `ProductController` |
| PUT | `/api/v1/products/{productKey}/thing-model` | `ProductController` |
| POST | `/api/v1/provision/exchange` | `ProvisionController` |
| GET | `/api/v1/provision/token` | `ProvisionController` |
| POST | `/api/v1/provision/token` | `ProvisionController` |
| GET | `/api/v1/tenants` | `TenantController` |
| POST | `/api/v1/tenants` | `TenantController` |
| POST | `/api/v1/tenants/self-service` | `TenantController` |
| DELETE | `/api/v1/tenants/{tenantId}` | `TenantController` |
| GET | `/api/v1/tenants/{tenantId}` | `TenantController` |
| PUT | `/api/v1/tenants/{tenantId}` | `TenantController` |
| GET | `/api/v1/tenants/{tenantId}/billing` | `TenantController` |
| GET | `/api/v1/tenants/{tenantId}/members` | `TenantController` |
| POST | `/api/v1/tenants/{tenantId}/members` | `TenantController` |
| DELETE | `/api/v1/tenants/{tenantId}/members/{userId}` | `TenantController` |
| PUT | `/api/v1/tenants/{tenantId}/members/{userId}/role` | `TenantController` |
| POST | `/api/v1/tenants/{tenantId}/switch` | `TenantController` |

## aiot-home-service（24）

| Method | Path | Controller |
| --- | --- | --- |
| GET | `/api/v1/homes` | `HomeController` |
| POST | `/api/v1/homes` | `HomeController` |
| DELETE | `/api/v1/homes/{homeId}` | `HomeController` |
| GET | `/api/v1/homes/{homeId}` | `HomeController` |
| PUT | `/api/v1/homes/{homeId}` | `HomeController` |
| GET | `/api/v1/homes/{homeId}/members` | `HomeController` |
| POST | `/api/v1/homes/{homeId}/members` | `HomeController` |
| DELETE | `/api/v1/homes/{homeId}/members/{userId}` | `HomeController` |
| PUT | `/api/v1/homes/{homeId}/members/{userId}/role` | `HomeController` |
| GET | `/api/v1/homes/{homeId}/permission/check` | `HomeController` |
| GET | `/api/v1/internal/homes/{homeId}/permission/check` | `InternalHomeController` |
| GET | `/api/v1/internal/homes/{homeId}/relation/check` | `InternalHomeController` |
| GET | `/api/v1/rooms` | `RoomController` |
| POST | `/api/v1/rooms` | `RoomController` |
| DELETE | `/api/v1/rooms/{roomId}` | `RoomController` |
| PUT | `/api/v1/rooms/{roomId}` | `RoomController` |
| POST | `/api/v1/users/login` | `UserController` |
| DELETE | `/api/v1/users/me` | `UserController` |
| GET | `/api/v1/users/me` | `UserController` |
| PUT | `/api/v1/users/me` | `UserController` |
| PUT | `/api/v1/users/me/password` | `UserController` |
| POST | `/api/v1/users/register` | `UserController` |
| DELETE | `/api/v1/users/{userId}/dsar` | `UserController` |
| GET | `/api/v1/users/{userId}/export` | `UserController` |

## aiot-mqtt-adapter（1）

| Method | Path | Controller |
| --- | --- | --- |
| POST | `/api/v1/mqtt/messages` | `MqttIngressController` |

## aiot-rule-engine（30）

| Method | Path | Controller |
| --- | --- | --- |
| GET | `/api/v1/admin/ai/evals/{sceneType}/regression-gate` | `OpsAdminController` |
| GET | `/api/v1/admin/ai/persistence/business-live-flow` | `OpsAdminController` |
| POST | `/api/v1/admin/ai/persistence/control-plane/drain` | `OpsAdminController` |
| GET | `/api/v1/admin/ai/persistence/history/detail` | `OpsAdminController` |
| GET | `/api/v1/admin/ai/persistence/query` | `OpsAdminController` |
| GET | `/api/v1/admin/ai/persistence/status` | `OpsAdminController` |
| GET | `/api/v1/admin/alarms` | `OpsAdminController` |
| POST | `/api/v1/admin/alarms/{alarmId}/ack` | `OpsAdminController` |
| POST | `/api/v1/admin/alarms/{alarmId}/resolve` | `OpsAdminController` |
| GET | `/api/v1/admin/audits` | `OpsAdminController` |
| GET | `/api/v1/admin/dashboard/overview` | `OpsAdminController` |
| GET | `/api/v1/admin/work-orders` | `OpsAdminController` |
| POST | `/api/v1/admin/work-orders/sla/check` | `OpsAdminController` |
| POST | `/api/v1/admin/work-orders/{workOrderId}/claim` | `OpsAdminController` |
| POST | `/api/v1/admin/work-orders/{workOrderId}/resolve` | `OpsAdminController` |
| GET | `/api/v1/ai/cases/search` | `AiDiagnosisController` |
| POST | `/api/v1/ai/diagnosis` | `AiDiagnosisController` |
| POST | `/api/v1/ai/diagnosis/report` | `AiDiagnosisController` |
| POST | `/api/v1/ai/feedback` | `AiDiagnosisController` |
| POST | `/api/v1/ai/rule-drafts` | `AiRuleDraftController` |
| GET | `/api/v1/ai/rules` | `AiRuleController` |
| POST | `/api/v1/ai/rules/draft` | `AiRuleController` |
| DELETE | `/api/v1/ai/rules/{ruleId}` | `AiRuleController` |
| PUT | `/api/v1/ai/rules/{ruleId}` | `AiRuleController` |
| POST | `/api/v1/ai/rules/{ruleId}/approve` | `AiRuleController` |
| POST | `/api/v1/ai/rules/{ruleId}/reject` | `AiRuleController` |
| GET | `/api/v1/internal/ops/devices/{deviceIdentity}/summary` | `InternalOpsController` |
| DELETE | `/api/v1/ops/dlq` | `DeadLetterController` |
| GET | `/api/v1/ops/dlq` | `DeadLetterController` |
| POST | `/api/v1/ops/dlq/{recordId}/replay` | `DeadLetterController` |

## 服务 OpenAPI 定义核对（含 Controller 的服务）

含 Controller 的服务是否均有类级 `@OpenAPIDefinition`（SSOT：各服务 `*Application.java`）：**是**（全部齐备）。

| Service | 含 Controller | @OpenAPIDefinition |
| --- | --- | --- |
| aiot-auth-service | 是 | 是 |
| aiot-data-parser | 是 | 是 |
| aiot-device-service | 是 | 是 |
| aiot-home-service | 是 | 是 |
| aiot-mqtt-adapter | 是 | 是 |
| aiot-rule-engine | 是 | 是 |

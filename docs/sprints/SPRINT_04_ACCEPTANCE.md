# Sprint 4 需求定义与验收单

## 功能模块：指令下发与全链路测试域 (Command & E2E Testing)

### 1. 业务背景
打通云端 API 到边缘设备的控制下发闭环：desired 变更 → downlink (`COMMAND_DISPATCH`) → 设备回执 (`COMMAND_ACK`) → 影子 `reported` 回写收敛 (`delta=0`)，并以端到端自动化测试（含千级设备并发）验证全链路正确性与性能。

> 范围与判定锚点：`docs/PROJECT_STATUS.md` 里程碑 4（任务 4.1–4.3，**全部勾选 `[x]`**）；`.trae/governance/capability-register.json` 能力 `command-control-loop`（`must_have=true / closed=true`，evidence 含脚本 + IT + 契约 + 迁移）。

### 2. 验收标准 (Acceptance Criteria)

#### 2.1 云端指令下发通道建立 (task 4.1 → AC-4.1)
*   **[AC-4.1]**: 当 `DeviceService` 接收到控制指令（或影子 `desired` 变更）时，必须将 `device_command` 记录落库（`command_id` 唯一幂等键 + `PENDING/SENT/ACKED/FAILED/TIMEOUT` 状态机），并投递 `COMMAND_DISPATCH` 下行事件；MQTT 桥接向下行 topic `/sys/{productId}/{deviceName}/thing/service/property/set` 下发成功后，必须经内部接口（`X-Internal-Token`）回填 `message_id`。

#### 2.2 指令回执与影子状态同步 (task 4.2 → AC-4.2)
*   **[AC-4.2]**: 设备回执 `COMMAND_ACK(SUCCESS)` 时，必须将指令置 `ACKED` 并记录 `acked_at`，回写影子 `reported` 使 `desired/reported` 的 `delta` 收敛为 0；回执失败或超时未回执的指令必须置 `FAILED/TIMEOUT` 且可观测。

#### 2.3 端到端 (E2E) 自动化集成测试 (task 4.3 → AC-4.3)
*   **[AC-4.3]**: 必须提供端到端集成测试覆盖 `desired → downlink → ack → 影子收敛`；并提供千级设备并发压测脚本，输出可机读报告（success / ack / 收敛率 / p95 延迟），全部判据满足方判 `passed`。

### 3. 验证结果 (Verification / Sign-off)

*   [x] `[AC-4.1]` - 已实现 (`DeviceCommandServiceImpl.submitCommand`/`handleShadowDispatch`/`publishCommandDispatch`；下行桥接 `aiot-mqtt-adapter` `DownlinkPublisher`/`CommandDispatchSubscriber`/`DeviceCommandDispatchClient`；回填入口 `InternalDeviceCommandController.markDispatched` → `POST /api/v1/internal/devices/commands/{commandId}/dispatched`；Flyway `aiot-db-migrator/.../V1_1_10__device_command_loop.sql`；契约 `edge/contracts/device_command.schema.json`)
*   [x] `[AC-4.2]` - 已实现 (`DeviceCommandServiceImpl.handleAck` → `STATUS_ACKED` + `ackedAt` + `deviceShadowService.updateReportedShadow`；影子回写 `DeviceShadowServiceImpl.updateReportedShadow`；超时扫描 `DeviceCommandServiceImpl.markTimeouts`；指标 `aiot.device.command.{submitted,acked,failed,timeout}.total`)
*   [x] `[AC-4.3]` - 已实现 (`aiot-device-service/.../DeviceCommandLoopIntegrationTest.desiredChangeShouldDispatchAckAndConvergeShadowDelta` 断言 desired→dispatch→ack→ACKED→reported 回写→`delta.isEmpty()`；千级并发压测 `scripts/test_command_loop_concurrency.sh` `Implements [AC-4.3]`，输出 `artifacts/command-loop/concurrency-report.json`，判据 success/ack/收敛率 ≥0.99 且 p95 ≤5000ms)
*   [x] 配套单测 - `InternalDeviceCommandControllerTest` / `aiot-mqtt-adapter` `DownlinkPublisherTest` / `CommandDispatchSubscriberTest`

> 独立验证报告：`.trae/reports/spec-review-d1-d5-d4-landing.md`（D1 指令闭环逐条判定：4.1/4.2 判「实现」；4.3 当时判「缺失」，后由 `scripts/test_command_loop_concurrency.sh` 补齐 → 能力 `command-control-loop` 现 `closed=true`）。
> 判定纪律：本 Sprint 对应里程碑 4，任务 4.1–4.3 在 `docs/PROJECT_STATUS.md` 中均勾选，且 `command-control-loop`（must_have）`closed=true`，故 3 条 AC **全判 `[x]`**，每条均附可核实代码/脚本证据锚点。

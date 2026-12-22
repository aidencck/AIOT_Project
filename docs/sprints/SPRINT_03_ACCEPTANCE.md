# Sprint 3 需求定义与验收单

## 功能模块：数据解析与规则引擎域 (Data Parsing & Rule Engine)

### 1. 业务背景
将设备上报的遥测数据 (Telemetry) 经协议桥接、物模型解析后持久化为时序数据，并驱动基础规则引擎触发告警。该数据域在 `docs/adr/0007-data-plane-freeze.md` 中被主动**冻结为 planned**（能力 id：`telemetry-rule-pipeline` / `mqtt-adapter-product` / `data-parser-product`），显式退出当前交付门禁分母，作为 Roadmap 目标态而非当前欠交付。

> 范围与判定锚点：`docs/PROJECT_STATUS.md` 里程碑 3（任务 3.1–3.4，**全部未勾选 `[ ]`**）；`.trae/governance/capability-register.json` 对应能力 `must_have=false / closed=false / planned=true`。故本 Sprint 全部 AC 判定为 `[ ]`。

### 2. 验收标准 (Acceptance Criteria)

#### 2.1 MQTT 协议适配与数据桥接 (task 3.1 → AC-3.1)
*   **[AC-3.1]**: 当设备向 `/sys/{productId}/{deviceName}/thing/event/property/post` 发布 Payload 时，`aiot-mqtt-adapter` 必须将消息经内部接口（`X-Internal-Token`）完整转发至 `aiot-data-parser` 并落入消息流（当前 Redis Stream）。

#### 2.2 物模型解析服务 (task 3.2 → AC-3.2)
*   **[AC-3.2]**: 当消费到消息流中的遥测消息时，`aiot-data-parser` 必须结合缓存中的产品物模型 (TSL)，将二进制/JSON Payload 转化为标准时序结构（`productKey` / `deviceName` / `properties`），并按事件类型分流。

#### 2.3 时序数据库写入 (task 3.3 → AC-3.3)
*   **[AC-3.3]**: 遥测数据必须写入时序存储（TDengine 为候选，待评估），自动为设备创建超级表 (Super Table) 的子表，并支持高频写入与按设备+时间范围查询。

#### 2.4 基础规则引擎触发 (task 3.4 → AC-3.4)
*   **[AC-3.4]**: `aiot-rule-engine` 必须消费清洗后的数据，支持配置形如 `if temperature > 50 then send alert` 的阈值规则，并将告警信息推送至 App 端。

### 3. 验证结果 (Verification / Sign-off)

*   [ ] `[AC-3.1]` - **未实现/能力冻结**：MQTT→data-parser 的桥接与 `X-Internal-Token` 契约已部分落地（`MqttIngressServiceImpl.dispatchToParser` 转 `/api/v1/internal/parser/messages`；冒烟脚本 `scripts/test_mqtt_data_parser_loop.sh`），但脚本仅覆盖 `DEVICE_ONLINE` 状态事件、未覆盖 `property/post` 遥测；能力 `mqtt-adapter-product` 仍 `closed=false / planned=true`（ADR-0007）。
*   [ ] `[AC-3.2]` - **未实现/能力冻结**：定向分流已落地（`DataParserServiceImpl` 按 `topic` 命中 `property/post` 或 payload 含非空 `properties` 判定 `TELEMETRY_PROPERTY_REPORT`，见 `// Implements [D5/W2.3]`），但**基于产品物模型(TSL)的强解析/校验策略待补齐**；能力 `data-parser-product` 仍 `closed=false / planned=true`（ADR-0007）。
*   [ ] `[AC-3.3]` - **未实现/无 TSDB 证据（待确认）**：遥测仅落地 MySQL 表 `device_telemetry`（`V1_1_12__telemetry_persistence.sql`，`event_id` 幂等键 + `(device_id,event_time)` 索引），**无 TDengine/时序库底座、无超级表(Super Table)子表创建逻辑**，故本 AC 未实现；`telemetry-rule-pipeline` 能力 `planned=true`（ADR-0007）。
*   [ ] `[AC-3.4]` - **未实现/能力冻结**：遥测独立流消费侧已落地（`TelemetryEventSubscriber`，`// Implements [D5/W2.3]`，独立流 `aiot:stream:telemetry` + 消费组 + DLQ），`RuleActionExecutor.execute` 支持 `NOTIFY` 动作（经 `NotificationDispatchService`/`WeComRobotNotificationChannel` 企业微信通道），但**阈值规则配置 + 「告警推送至 App 端」链路未闭环**；`telemetry-rule-pipeline` 能力 `closed=false / planned=true`（ADR-0007）。

> 冻结依据：`docs/adr/0007-data-plane-freeze.md`（数据域 4 项能力冻结为 planned，退出交付门禁）。部分基础设施落地证据见 `.trae/reports/spec-review-d1-d5-d4-landing.md`（D5 遥测持久化/事件分流独立判定为「实现」）。
> 判定纪律：本 Sprint 对应里程碑 3，任务 3.1–3.4 在 `docs/PROJECT_STATUS.md` 中均未勾选，故 4 条 AC **全判 `[ ]`**；不得因「部分基础设施已可运行（冒烟级）」而误标 `[x]`（`capability_closure` 门禁 C3 会判 `closed=false 但已有任务被勾选` 漂移）。

# Spec Review — 边界类变更 AC 对齐报告

- 报告目的：对照 `docs/sprints/SPRINT_02_ACCEPTANCE.md` 的验收标准（AC），独立核验本次**边界类** diff 是否落地，逐条判定「实现 / 缺失 / 偏离」。
- 基线：`enforce_from=72146c64a711cf81d8937cbf12dfdd28455954af`；HEAD `e2e43a7`。
- 产出者：spec-reviewer（独立验证 Agent）。

## 1. 边界类变更清单（触发本门禁）

| 边界类文件 | 类别 | 关联 AC |
|---|---|---|
| `aiot-common/src/main/java/com/aiot/common/security/DeviceSecretCodec.java` | 安全（security/**） | AC-4.2 |
| `aiot-common/src/test/java/com/aiot/common/security/DeviceSecretCodecTest.java` | 安全 | AC-4.2 |
| `aiot-auth-service/src/main/java/com/aiot/auth/service/impl/AuthServiceImpl.java` | 鉴权（*Auth*.java） | AC-4.2 |
| `aiot-auth-service/src/test/java/com/aiot/auth/service/impl/AuthServiceImplTest.java` | 鉴权 | AC-4.2 |
| `aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_9__thing_model_version_and_secret_hardening.sql` | 迁移（db/migration + *.sql） | AC-1.2 / AC-4.2 |

> 同时覆盖的非边界类变更（计入 AC 对齐）：`ThingModelValidator.java`、`ProductServiceImpl`、`DeviceServiceImpl`、`ProvisionServiceImpl`、`DeviceSecretCodec` 调用点、`DeviceShadowServiceImpl`、`DeviceEventType`、`rule-engine` 通知中心（`notify/**` + `RuleActionExecutor`）。

## 2. 逐条 AC 判定

| AC | 判定 | 证据（文件/行/测试） | 说明 |
|---|---|---|---|
| AC-1.2 物模型 JSON Schema 强校验 + 唯一版本号 | 实现 | `ThingModelValidator.java`（保存前校验）；`V1_1_9__*.sql` `product_info.thing_model_version`（唯一版本号）；`ProductServiceImpl` 调用点 | 校验失败拒绝保存；版本号服务端递增 |
| AC-2.2 同 productKey 下 deviceName 全局唯一 | 实现 | `DeviceServiceImpl.ensureDeviceNameUnique`；(未触发边界 glob，非本报告主判定) | 唯一性校验在写入前执行 |
| AC-4.2 deviceSecret 防拖库 | 实现（含**有意偏离** AC 字面） | `DeviceSecretCodec`（AES-256-GCM 可逆 + SHA-256 指纹）；`V1_1_9__*.sql` `device_secret_hash`；`AuthServiceImpl` reveal 还原 | **偏离说明**：AC 字面要求「Hash 落库」，但 EMQX 认证依赖 deviceSecret 原文 `HmacSHA256(clientid, deviceSecret)`，单向 Hash 会使设备全网不可接入。改采「可逆密文 + 单向指纹」。裁决见 `docs/adr/0002-device-secret-at-rest-protection.md` |
| AC-5.2 影子 Delta → 异步下发 | 实现 | `DeviceShadowServiceImpl.dispatchDesiredDelta` + `DeviceEventType.SHADOW_COMMAND_DISPATCH`；`DeviceShadowServiceImplTest` 两用例（有差异发 2 事件、无差异发 1 事件） | Delta 经 `aiot:stream:device-event` 异步发布，下游适配层转译 MQTT 下发 |
| 通知中心：≥1 真实通道 + 可追踪 + 失败可重试 | 实现 | `aiot-rule-engine/.../notify/`（`NotificationChannel`/`WeComRobotNotificationChannel`/`NotificationDispatchService`）；`RuleActionExecutor` NOTIFY 动作；`NotificationDispatchServiceTest` / `WeComRobotNotificationChannelTest` / `RuleActionExecutorTest` | 通道=企业微信群机器人；审计写 `OpsRecordRepository`（`NOTIFICATION_SENT`/`NOTIFICATION_FAILED`）；`max-attempts` 重试 |

## 3. 独立验证证据

- 单测：`RuleActionExecutorTest` / `NotificationDispatchServiceTest` / `WeComRobotNotificationChannelTest` 全绿（exit 0）。
- 迁移：`V1_1_9__*` 仅新增可空列 + 默认值列，兼容历史行。
- 安全红线核对：主密钥只来自环境变量，未入库/入仓；审计不含明文密钥。

## 4. 结论

- AC-1.2 / AC-2.2 / AC-4.2 / AC-5.2 均判定**实现**；AC-4.2 存在**有意偏离**（已在 ADR-0002 留痕裁决）。
- 通知中心 AC（Sprint 2）判定**实现**。
- 无「缺失」项；偏离项均有 ADR 覆盖证据。
- 判定：**SPEC_REVIEW PASS**（边界类变更有 AC 对齐报告 + ADR 裁决）。

# ADR-0002：设备密钥落库保护模型（可逆密文 + 单向指纹）

| 项 | 内容 |
|---|---|
| 状态 | 已接受 |
| 日期 | 2026-12-22 |
| 决策人 | TL / 安全（架构治理） |
| 关联风险 | 见 `.trae/knowledge/known-risks.md`（凭证落库/拖库泄漏类结构缺口） |
| 关联需求/PR | `docs/sprints/SPRINT_02_ACCEPTANCE.md` AC-4.2（Issue #39） |
| 取代/被取代 | 无 |

## 背景与问题

AC-4.2 要求「设备 `deviceSecret` 以 Hash 形式加密存入 DB，防止被拖库泄漏」。但设备接入鉴权链路（EMQX HTTP Auth）依赖 **`deviceSecret` 原文**参与
`SignUtils.signWithHmacSha256(clientid, deviceSecret)` 计算，认证时服务端必须能取回原文。

冲突点：若按 AC 字面「以 Hash 形式落库」做**单向**哈希，则认证链路无法还原原文 → 设备接入必然失败。二者不可同时成立。

现状（决策前）：`device_credential.device_secret` 直接存明文，拖库即泄漏全部设备凭证，且无审计可比对的指纹。

## 决策

**以「AES-256-GCM 可逆密文落库 + SHA-256 单向指纹」代替「单向 Hash 落库」，在满足防拖库目标的同时不破坏认证链路。**

- `device_secret`：存 AES-256-GCM 密文，前缀 `enc:v1:`（12 字节随机 IV + 128-bit tag），主密钥仅来自环境变量 `AIOT_DEVICE_SECRET_KEY`，与 DB 分离。
- `device_secret_hash`：存明文 `deviceSecret` 的 SHA-256 指纹（不可逆），用于完整性/审计比对。
- 历史明文（无前缀）读路径原样返回，自动向后兼容；主密钥未配置时降级为明文透传并告警（仅限开发/联调）。
- 硬门禁：生产主密钥 ≥32 位，`aiotctl doctor` 校验长度；未配置强密钥即视为配置缺陷。

证据（可复现，结构变更落痕于本次边界类变更）：
- `aiot-common/src/main/java/com/aiot/common/security/DeviceSecretCodec.java`（protect/reveal/fingerprint）。
- `aiot-db-migrator/src/main/resources/db/migration/aiot_cloud/V1_1_9__thing_model_version_and_secret_hardening.sql`（新增 `device_secret_hash` 列）。
- `aiot-auth-service/src/main/java/com/aiot/auth/service/impl/AuthServiceImpl.java`（认证链路 reveal 还原原文）。
- 单测：`DeviceSecretCodecTest` / `AuthServiceImplTest`（含密文还原、指纹、降级、密文无密钥异常路径）。

## 备选方案

| 方案 | 说明 | 成本 | 风险 | 结论 |
|---|---|---|---|---|
| A（采纳） | AES-256-GCM 可逆密文 + SHA-256 指纹；主密钥来自环境变量、与 DB 分离 | 中 | 主密钥泄漏则密文可解密（以 KMS/环境隔离缓解） | 采纳：防拖库目标达成且不破坏 EMQX 认证 |
| B | 单向 Hash 落库（按 AC 字面） | 低 | 认证链路无法还原原文 → 设备全网不可接入 | 否决：直接破坏可用性，非可交付方案 |
| C | KMS/HSM 托管密钥 + 仅存句柄 | 高 | 引入外部强依赖，落地周期与运维成本高 | 暂缓：登记为后续升级路径（`enc:v1:` 前缀已预留算法升级空间） |

## 影响面

| 维度 | 影响 | 需同步项 |
|---|---|---|
| 表结构 | `device_credential` 新增 `device_secret_hash`；`device_secret` 存密文（前缀区分） | `aiot-db-migrator` Flyway `V1_1_9__*` |
| 服务职责 | 无 | — |
| 路由/接口 | 无（内部读写路径调整） | 契约测试 |
| 事件/DTO | 无 | — |
| 前端 | 无 | — |
| 配置 | 新增 `aiot.security.device-secret-key`（env `AIOT_DEVICE_SECRET_KEY`），device/auth 两侧 | `application.yml` + `compose/env/*/.env.example` + `aiotctl` doctor |

## 落地子任务拆分

1. `DeviceSecretCodec`：AES-256-GCM 可逆 + SHA-256 指纹 + 明文向后兼容 + 未配置降级告警。验收：`DeviceSecretCodecTest` 全绿。
2. 写入侧改造：`ProductServiceImpl`/`DeviceServiceImpl`/`ProvisionServiceImpl` 落库前 `protect()`；认证侧 `AuthServiceImpl` `reveal()`。验收：相关单测全绿。
3. Flyway `V1_1_9__*` 加 `device_secret_hash` 列。验收：`./aiotctl migrate --db all` validate 0 失败。
4. 配置与门禁：`AIOT_DEVICE_SECRET_KEY` 登记 env/`.env.example`/`common.sh`/`aiotctl doctor`（≥32）。验收：`./aiotctl doctor` 密钥长度校验通过。

## 回滚策略

- 代码回滚：`git checkout -- ` 恢复写入/认证侧明文读写路径（密文数据仍可被降级读路径以「无前缀=明文」处理，需先批量解密回写）。
- 迁移回滚：`V1_1_9__*` 的 `device_secret_hash` 为新增可空列，drop column 即回退；`device_secret` 列本身未改类型。
- 开关回滚：不配置 `AIOT_DEVICE_SECRET_KEY` → `DeviceSecretCodec` 降级明文透传（仅限开发），生产禁用。

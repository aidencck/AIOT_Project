-- =============================================================================
-- Implements [P0-C] device_command.status 取值集 DB 级 CHECK 约束（aiot_cloud）
--
-- 背景：device_command 承载云端指令下发闭环，状态机
--       PENDING -> SENT -> ACKED / FAILED / TIMEOUT。
--       此前 status 仅靠列注释约定取值（V1_1_10），DB 层无约束，可写入任意非法状态，
--       无法与 Service 层跃迁白名单形成双重兜底。本迁移补齐数据层防线。
--
-- 约束取值集与 V1_1_10 device_command.status 注释、DeviceCommandServiceImpl 状态常量一致：
--       ('PENDING','SENT','ACKED','FAILED','TIMEOUT')。
--
-- 版本要求：CHECK 约束自 MySQL 8.0.16 起强制生效；8.0.16 之前解析但忽略 CHECK。
--           本项目 aiot_cloud 使用的 MySQL 版本已 >= 8.0.16（见部署基线），约束实际强制。
--           若存量库存在越界 status（历史脏数据），ADD CONSTRAINT 将失败——本表为 V1_1_10
--           新增表，status 仅由本服务按状态机写入，正常无越界值；如有需先 UPDATE 归位再执行。
--
-- 幂等：Flyway 版本化迁移，一次性顺序 apply；ALTER ADD CONSTRAINT 无 IF NOT EXISTS，
--       依赖 flyway_schema_history_aiot_cloud 保证只执行一次。
-- 回滚：ALTER TABLE `device_command` DROP CONSTRAINT `ck_device_command_status`;
-- =============================================================================

ALTER TABLE `device_command`
    ADD CONSTRAINT `ck_device_command_status`
        CHECK (`status` IN ('PENDING', 'SENT', 'ACKED', 'FAILED', 'TIMEOUT'));

-- Implements [BO-9] OTA 任务乐观锁：ota_upgrade_task 增加 version 版本号，配合 MyBatis-Plus
-- OptimisticLockerInnerInterceptor 防止并发上报 success/failed 计数（以及并发取消）时后写覆盖先写。
-- 风格对齐 V1_1_4__optimistic_lock_version.sql（device_info）；AFTER update_time 放置，与实体字段顺序一致。
ALTER TABLE `ota_upgrade_task`
    ADD COLUMN `version` int NOT NULL DEFAULT 0 COMMENT '乐观锁版本号' AFTER `update_time`;

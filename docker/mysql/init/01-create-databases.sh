#!/bin/bash
set -e
# MySQL 官方镜像会 source 此脚本，此时 MYSQL_ROOT_PASSWORD / MYSQL_PASSWORD 环境变量已可用。
# 使用 shell 变量展开，避免 .sql 中 ${MYSQL_PASSWORD} 被当作字面量导致密码错配。
mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" <<-EOSQL
CREATE DATABASE IF NOT EXISTS aiot_cloud DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE IF NOT EXISTS aiot_home  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- 应用账号 aiot_app 密码取自独立 env MYSQL_PASSWORD（不再复用 MYSQL_ROOT_PASSWORD）。
CREATE USER IF NOT EXISTS 'aiot_app'@'%' IDENTIFIED BY '${MYSQL_PASSWORD}';
-- 最小权限（H5）：显式列出 DML + 迁移所需 DDL，禁止 GRANT ALL（不再隐含 GRANT/OPTION 等全局能力）。
-- 未完全收敛说明：Flyway 迁移当前由 aiot_app 执行（scripts/migrate_database.sh 默认 MYSQL_USER=aiot_app），
--   故必须保留建表/改表/删表/索引/外键/视图权限，否则 G3 迁移失败；后续应新建专用 aiot_migrator 账号、
--   将迁移凭据切到该账号，届时 aiot_app 方可收敛为纯 DML（SELECT, INSERT, UPDATE, DELETE）。
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX, REFERENCES, CREATE VIEW, SHOW VIEW ON aiot_cloud.* TO 'aiot_app'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, INDEX, REFERENCES, CREATE VIEW, SHOW VIEW ON aiot_home.*  TO 'aiot_app'@'%';
-- 主机保留 '%'：容器网络内容器主机名/IP 动态，收窄为固定网段会破坏应用与迁移容器互联（容器网络既有约定）。
FLUSH PRIVILEGES;
EOSQL

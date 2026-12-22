---
status: active
owner: architecture
fact_source: code
updated_at: 2026-12-22
---

# AIoT 统一错误码目录（ResultCode）

> 本文档为 `aiot-common/src/main/java/com/aiot/common/api/ResultCode.java` 的投影，SSOT=代码，禁手改。
> `类型` 判定：`传输语义码` = code < 1000（HTTP 传输层语义）；`业务域码` = code ≥ 40000（5 位业务域编码）。

| code | 常量名 | 含义 | 类型 |
|---|---|---|---|
| 200 | SUCCESS | 操作成功 | 传输语义码 |
| 500 | FAILED | 操作失败 | 传输语义码 |
| 400 | VALIDATE_FAILED | 参数检验失败 | 传输语义码 |
| 40001 | PARAM_MISSING | 缺少必填参数 | 业务域码 |
| 40002 | REQUEST_BODY_INVALID | 请求体格式错误 | 业务域码 |
| 40901 | SHADOW_VERSION_CONFLICT | 设备影子版本冲突 | 业务域码 |
| 404 | RESOURCE_NOT_FOUND | 资源不存在 | 传输语义码 |
| 405 | METHOD_NOT_ALLOWED | 请求方法不支持 | 传输语义码 |
| 401 | UNAUTHORIZED | 暂未登录或token已经过期 | 传输语义码 |
| 403 | FORBIDDEN | 没有相关权限 | 传输语义码 |
| 40401 | DEVICE_NOT_FOUND | 设备不存在 | 业务域码 |
| 40402 | PRODUCT_NOT_FOUND | 产品不存在 | 业务域码 |
| 50301 | DEVICE_OFFLINE | 设备已离线，无法下发指令 | 业务域码 |
| 40902 | IDEMPOTENT_REPLAY | 重复请求：幂等键已被处理 | 业务域码 |

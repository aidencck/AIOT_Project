package com.aiot.common.api;

public enum ResultCode {
    SUCCESS(200, "操作成功"),
    FAILED(500, "操作失败"),
    VALIDATE_FAILED(400, "参数检验失败"),
    PARAM_MISSING(40001, "缺少必填参数"),
    REQUEST_BODY_INVALID(40002, "请求体格式错误"),
    SHADOW_VERSION_CONFLICT(40901, "设备影子版本冲突"),
    RESOURCE_NOT_FOUND(404, "资源不存在"),
    METHOD_NOT_ALLOWED(405, "请求方法不支持"),
    UNAUTHORIZED(401, "暂未登录或token已经过期"),
    FORBIDDEN(403, "没有相关权限"),
    DEVICE_NOT_FOUND(40401, "设备不存在"),
    PRODUCT_NOT_FOUND(40402, "产品不存在"),
    DEVICE_OFFLINE(50301, "设备已离线，无法下发指令"),
    IDEMPOTENT_REPLAY(40902, "重复请求：幂等键已被处理"),
    // 域段补齐（T-API-12 / ADR-0012）：改写自原用泛化码抛出的真实错误路径
    PROVISION_TOKEN_INVALID(40101, "配网 Token 无效或已过期"),
    ROOM_NOT_FOUND(40403, "房间不存在"),
    TENANT_NOT_FOUND(40404, "租户不存在"),
    OTA_FIRMWARE_ALREADY_EXISTS(40903, "同产品版本固件包已存在"),
    TENANT_MEMBER_EXISTS(40904, "用户已是该租户成员"),
    // 网关传输语义码（T-API-13 / ADR-0012）：网关自身产生的传输层错误，code 与 HTTP 状态码一一对齐（<1000）
    TOO_MANY_REQUESTS(429, "请求过于频繁，请稍后重试"),
    SERVICE_UNAVAILABLE(503, "服务暂时不可用，请稍后重试"),
    GATEWAY_TIMEOUT(504, "网关请求超时");

    private final Integer code;
    private final String message;

    ResultCode(Integer code, String message) {
        this.code = code;
        this.message = message;
    }

    public Integer getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}

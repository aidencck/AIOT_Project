package com.aiot.rule.notify;

/**
 * 通知通道抽象（接口隔离，可随通知中心拆分为独立微服务复用）。
 * Implements [AC-Notify]：rule-engine 通知中心动作经统一通道接口下发，
 * 新增短信/邮件/企业微信通道时无需改动规则执行核心。
 */
public interface NotificationChannel {

    /**
     * 通道类型标识（大写，如 WECOM/EMAIL/SMS），用于按配置选择通道。
     */
    String type();

    /**
     * 通道是否已启用（未配置凭证时返回 false，调用方安全跳过）。
     */
    boolean enabled();

    /**
     * 发送通知。实现须自行吞掉网络异常并返回结果对象，不得向上抛出未受检异常，
     * 以保证 dispatcher 的重试与审计链路稳定。
     */
    NotificationResult send(NotificationMessage message);
}

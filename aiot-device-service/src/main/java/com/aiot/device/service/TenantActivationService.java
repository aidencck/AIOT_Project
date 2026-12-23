package com.aiot.device.service;

/**
 * 租户激活事件埋点服务（Implements [T3]，对齐 GAP-04）。
 *
 * <p><b>激活判据</b>：某租户「首台设备接入」（{@link #markDeviceProvisioned(String)}）
 * 与「首条命令闭环 desired→ack→影子收敛」（{@link #markCommandLoopClosed(String)}）<b>均发生</b>
 * 时，判定该租户「已激活」，并对 {@code tenant_activation_total} 计数器每租户至多 +1。</p>
 *
 * <p><b>可剥离边界</b>：以接口隔离激活埋点能力，实现类不泄漏到 controller/调用方，调用方仅依赖
 * 本接口（依赖倒置）。后续若把增长埋点独立成微服务或事件流，仅需替换实现（ADR-0014 边界预留）。</p>
 *
 * <p><b>可关停</b>：埋点可经 {@code aiot.growth.activation.enabled=false} 关停；埋点异常一律吞掉，
 * 绝不影响设备接入/指令闭环主链路的业务正确性。</p>
 */
public interface TenantActivationService {

    /**
     * 上报「该租户首台设备接入」（幂等）。
     *
     * @param tenantId 租户 ID；空白时忽略
     */
    void markDeviceProvisioned(String tenantId);

    /**
     * 上报「该租户首条命令闭环 desired→ack→影子收敛」（幂等）。
     *
     * @param tenantId 租户 ID；空白时忽略
     */
    void markCommandLoopClosed(String tenantId);

    /**
     * 查询该租户是否已激活（两个判据均已满足）。
     *
     * @return 已激活返回 {@code true}
     */
    boolean isActivated(String tenantId);
}

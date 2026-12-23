package com.aiot.device.metrics;

/**
 * 租户总数来源（SPI，便于替换/测试与 fail-open）。
 *
 * <p>用于计算 {@code tenant_activation_rate = 已激活租户数 ÷ 租户总数}。实现须保证：
 * 数据源缺失/异常时返回 {@code 0}（fail-open），由 {@link TenantActivationMetrics} 兜底为 0 速率。</p>
 */
@FunctionalInterface
public interface TenantTotalProvider {

    /**
     * 当前租户总数；缺失/异常时返回 {@code 0}。
     */
    long totalTenants();
}

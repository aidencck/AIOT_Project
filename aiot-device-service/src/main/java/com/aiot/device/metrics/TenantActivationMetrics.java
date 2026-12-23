package com.aiot.device.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * 租户激活 Micrometer 指标组件（Implements [T3]，对齐 GAP-04）。
 *
 * <p>暴露两个 Prometheus 可抓指标：</p>
 * <ul>
 *     <li>Counter {@code tenant_activation_total}：累计激活租户数（每租户至多 +1）；</li>
 *     <li>Gauge {@code tenant_activation_rate}：租户激活率 = 已激活租户数 ÷ 租户总数
 *     （总数来源缺失/为 0 时 fail-open 为 0）。</li>
 * </ul>
 *
 * <p>指标名以「下划线字面量」注册：Micrometer 的 Prometheus 命名约定仅将非字母数字字符替换为
 * 下划线，故 {@code tenant_activation_total}/{@code tenant_activation_rate} 原样导出，
 * 与 recording rule / alert 表达式一致。</p>
 */
@Component
public class TenantActivationMetrics {

    /** 累计激活租户数（Prometheus: tenant_activation_total）。 */
    public static final String METRIC_TOTAL = "tenant_activation_total";

    /** 租户激活率（Prometheus: tenant_activation_rate）。 */
    public static final String METRIC_RATE = "tenant_activation_rate";

    private final Counter activationCounter;
    private final TenantTotalProvider totalProvider;

    public TenantActivationMetrics(MeterRegistry meterRegistry, TenantTotalProvider totalProvider) {
        this.totalProvider = totalProvider;
        this.activationCounter = Counter.builder(METRIC_TOTAL)
                .description("累计激活租户数（首台设备接入 ∧ 首条命令闭环，每租户至多 +1）")
                .register(meterRegistry);
        Gauge.builder(METRIC_RATE, this, TenantActivationMetrics::activationRate)
                .description("租户激活率 = 已激活租户数 ÷ 租户总数（总数来源缺失时 fail-open 为 0）")
                .register(meterRegistry);
    }

    /** 激活一个租户（由 {@code TenantActivationService} 在判据齐全时调用，每租户至多一次）。 */
    public void markActivated() {
        activationCounter.increment();
    }

    /** 当前累计激活租户数。 */
    public double activatedTenantCount() {
        return activationCounter.count();
    }

    /** 计算当前激活率；无租户总数来源时返回 0（fail-open）。 */
    public double activationRate() {
        long total = totalProvider == null ? 0L : totalProvider.totalTenants();
        if (total <= 0L) {
            // fail-open：无租户总数来源（缺失/为 0）时激活率为 0，避免除零
            return 0.0d;
        }
        return activationCounter.count() / (double) total;
    }
}

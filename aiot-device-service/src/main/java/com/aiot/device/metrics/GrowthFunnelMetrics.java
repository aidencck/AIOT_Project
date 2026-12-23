package com.aiot.device.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * 增长漏斗 Micrometer 指标组件（Implements [T3]，对齐 GAP-04 获客/留存段）。
 *
 * <p>在既有 activation 段（{@link TenantActivationMetrics}）之外，补齐漏斗两段的可度量事实源：</p>
 * <ul>
 *     <li>Counter {@code tenant_signup_total}（<b>获客</b>）：租户成功创建时每租户 +1；</li>
 *     <li>Gauge {@code tenant_retention_rate}（<b>留存</b>）：续约率 = 未过期有效套餐租户数 ÷ 有效套餐租户总数
 *     （分母为 0 或事实源缺失时 fail-open 为 0）。</li>
 * </ul>
 *
 * <p>指标名以「下划线字面量」注册：Micrometer 的 Prometheus 命名约定仅将非字母数字字符替换为下划线，
 * 故 {@code tenant_signup_total}/{@code tenant_retention_rate} 原样导出，与 recording rule / alert 表达式一致。</p>
 *
 * <p><b>可剥离边界</b>：留存计数经 SPI {@link TenantRetentionProvider} 注入，实现可替换（当前为
 * {@link TenantPlanRetentionProvider}，从 {@code tenant_plan} 计算），便于测试与后续替换事实源。</p>
 */
@Component
public class GrowthFunnelMetrics {

    /** 累计租户注册数（Prometheus: tenant_signup_total）。 */
    public static final String METRIC_SIGNUP_TOTAL = "tenant_signup_total";

    /** 租户续约率（Prometheus: tenant_retention_rate）。 */
    public static final String METRIC_RETENTION_RATE = "tenant_retention_rate";

    private final Counter signupCounter;
    private final TenantRetentionProvider retentionProvider;

    public GrowthFunnelMetrics(MeterRegistry meterRegistry, TenantRetentionProvider retentionProvider) {
        this.retentionProvider = retentionProvider;
        this.signupCounter = Counter.builder(METRIC_SIGNUP_TOTAL)
                .description("累计租户注册数（获客段：租户成功创建时 +1）")
                .register(meterRegistry);
        Gauge.builder(METRIC_RETENTION_RATE, this, GrowthFunnelMetrics::retentionRate)
                .description("租户续约率 = 未过期有效套餐租户数 ÷ 有效套餐租户总数（分母为 0 时 fail-open 为 0）")
                .register(meterRegistry);
    }

    /** 记一次租户注册（获客）。由 {@code TenantServiceImpl} 在租户创建成功路径调用。 */
    public void markSignup() {
        signupCounter.increment();
    }

    /** 当前累计注册租户数。 */
    public double signupCount() {
        return signupCounter.count();
    }

    /** 计算当前续约率；无有效套餐事实源（缺失/为 0）时返回 0（fail-open）。 */
    public double retentionRate() {
        TenantRetentionProvider.Counts counts = retentionProvider == null ? null : retentionProvider.counts();
        if (counts == null) {
            return 0.0d;
        }
        long total = counts.total();
        if (total <= 0L) {
            // fail-open：无有效套餐事实源（缺失/为 0）时续约率为 0，避免除零
            return 0.0d;
        }
        return counts.notExpired() / (double) total;
    }
}

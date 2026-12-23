package com.aiot.device.metrics;

/**
 * 租户留存事实来源（SPI，便于替换/测试与 fail-open）。
 *
 * <p>为 {@code tenant_retention_rate} 提供分子/分母计数，复用既有 {@link TenantTotalProvider} 的
 * SPI 风格：实现须保证数据源缺失/异常时返回 {@link Counts#empty()}（fail-open），
 * 由 {@link GrowthFunnelMetrics} 兜底为 0 速率。</p>
 *
 * <p><b>零 DDL</b>：仅对既有 {@code tenant_plan} 表做查询 + 计算，不新增表结构。</p>
 */
@FunctionalInterface
public interface TenantRetentionProvider {

    /**
     * 留存计数快照。
     *
     * <p>口径：{@code total} = 有效套餐租户总数（分母，{@code status=1} 的 {@code tenant_plan} 记录数）；
     * {@code notExpired} = 未过期有效套餐租户数（分子，{@code effective_to} 为空或 {@code >= now}）。
     * 续约率 = {@code notExpired / total}。</p>
     */
    Counts counts();

    /** 留存计数快照（分子 notExpired / 分母 total）。 */
    record Counts(long notExpired, long total) {

        /** 空快照（fail-open）。 */
        public static Counts empty() {
            return new Counts(0L, 0L);
        }
    }
}

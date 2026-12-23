package com.aiot.device.service;

/**
 * 商业化计量底座服务（Implements [T1]，GAP-01/02/03）。
 *
 * <p>以接口隔离计量能力边界：用量累加、用量查询、配额拦截、账单导出。实现类
 * 不泄漏到 controller，调用方仅依赖本接口，为后续把计量能力独立成微服务预留可剥离边界
 * （ADR-0014 影响面：计量归属待定）。</p>
 */
public interface MeteringService {

    /**
     * 累加记录租户某维度某周期的用量（幂等累加）。
     *
     * <p>存在 (tenantId, metricKey, period) 记录则 {@code quantity += delta}，不存在则插入。</p>
     *
     * @param tenantId  租户 ID
     * @param metricKey 计量维度键
     * @param period    计量周期（如 2026-12）
     * @param delta     本次增量
     */
    void recordUsage(String tenantId, String metricKey, String period, long delta);

    /**
     * 查询租户某维度某周期的累计用量。
     *
     * @return 累计用量；无记录返回 0
     */
    long getUsage(String tenantId, String metricKey, String period);

    /**
     * 尝试消费配额（配额拦截）。
     *
     * <p>超配则返回 {@code false} 且**不扣减**已用量；未配置配额时 fail-closed（返回 false）；
     * 恰好等于上限视为通过。</p>
     *
     * @return 通过并扣减返回 {@code true}；超配/未配置返回 {@code false}
     */
    boolean tryConsumeQuota(String tenantId, String quotaKey, String period, long amount);

    /**
     * 导出租户某周期的用量/账单文本（GAP-03 最小可用导出）。
     *
     * @return 该租户该周期的账单文本（无用量时输出空账单）
     */
    String exportBilling(String tenantId, String period);
}

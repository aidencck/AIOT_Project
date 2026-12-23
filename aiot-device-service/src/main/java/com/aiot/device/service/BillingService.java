package com.aiot.device.service;

import com.aiot.device.billing.BillView;

/**
 * 计费定价与账单结算服务（Implements [T1]）。
 *
 * <p>以接口隔离「计价 + 结算」能力边界：从计量事实源（{@code usage_metering}）读取用量，按可替换的
 * 定价来源（{@link com.aiot.device.billing.BillingPricingProvider}）计算金额并给出合计；结算单据生成
 * 具备幂等语义（同一 {@code (tenantId, period)} 至多计费一次）。</p>
 *
 * <p><b>可剥离边界</b>：实现类不泄漏到 controller，调用方仅依赖本接口与 {@link BillView}，为后续把计费能力
 * 独立成微服务预留解耦边界（对齐 {@link MeteringService} 的可剥离风格）。</p>
 *
 * <p><b>零 DDL</b>：仅基于既有 {@code usage_metering} 事实源 + 配置定价计算，不新增表/迁移。</p>
 */
public interface BillingService {

    /**
     * 计算租户某周期的账单（用量 × 单价 → 明细 + 合计）。
     *
     * @param tenantId 租户 ID
     * @param period   账期（如 2026-12）
     * @return 账单域视图（明细按 metric_key 升序；无用量时明细为空、合计为 0）
     */
    BillView computeBill(String tenantId, String period);

    /**
     * 生成租户某周期的结算单据文本（幂等）。
     *
     * <p>内容 = 既有用量导出（{@link MeteringService#exportBilling}）+ 定价明细 + 合计金额。
     * 同一 {@code (tenantId, period)} 重复调用结果一致，且不重复计费（进程内幂等键）。</p>
     *
     * @return 结算单据文本
     */
    String settleBill(String tenantId, String period);
}

package com.aiot.device.billing;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 计费账单域视图（Implements [T1] 计费定价与账单结算）。
 *
 * <p>为 {@link com.aiot.device.service.BillingService#computeBill} 的返回值：列出某租户某周期
 * 各计量维度的用量、命中单价与金额，并给出合计金额。货币单位由配置
 * {@code aiot.billing.currency} 决定（缺省 CNY）。</p>
 *
 * <p>与 API 响应 DTO（{@code com.aiot.device.dto.BillingResp}）解耦：域视图不泄漏到 controller 契约，
 * 为后续把计费能力独立成微服务预留可剥离边界。</p>
 */
@Data
public class BillView {

    /** 租户 ID。 */
    private String tenantId;

    /** 账期（如 2026-12）。 */
    private String period;

    /** 币种（如 CNY）。 */
    private String currency;

    /** 合计金额（各明细 amount 之和，BigDecimal 精确运算）。 */
    private BigDecimal totalAmount;

    /** 明细行（按 metric_key 升序）。 */
    private List<Item> items = new ArrayList<>();

    /** 单条计量维度的计价明细。 */
    @Data
    public static class Item {

        /** 计量维度键，如 device.online.count。 */
        private String metricKey;

        /** 周期内累计用量。 */
        private long quantity;

        /** 单价（每单位价格）；未配置定价时为 {@code null}。 */
        private BigDecimal unitPrice;

        /** 金额 = quantity × unitPrice；缺价时计 0。 */
        private BigDecimal amount;
    }
}

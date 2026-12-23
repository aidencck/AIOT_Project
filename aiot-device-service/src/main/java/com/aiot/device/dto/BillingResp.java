package com.aiot.device.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 租户账单响应（Implements [T1] 计费定价与账单结算）。
 *
 * <p>由 {@code GET /api/v1/tenants/{tenantId}/billing?period=YYYY-MM} 返回；字段与前端约定：
 * {@code tenantId/period/currency/totalAmount/items[{metricKey,quantity,unitPrice,amount}]}。</p>
 */
@Data
public class BillingResp {

    @Schema(description = "租户ID")
    private String tenantId;

    @Schema(description = "账期 YYYY-MM")
    private String period;

    @Schema(description = "币种")
    private String currency;

    @Schema(description = "合计金额")
    private BigDecimal totalAmount;

    @Schema(description = "计量明细行")
    private List<Item> items = new ArrayList<>();

    /** 单条计量维度计价明细。 */
    @Data
    public static class Item {

        @Schema(description = "计量维度键")
        private String metricKey;

        @Schema(description = "周期内用量")
        private long quantity;

        @Schema(description = "单价（未配置定价时为 null）")
        private BigDecimal unitPrice;

        @Schema(description = "金额 = 用量 × 单价（缺价计 0）")
        private BigDecimal amount;
    }
}

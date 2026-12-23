package com.aiot.device.service.impl;

import com.aiot.device.billing.BillView;
import com.aiot.device.billing.BillingPricingProvider;
import com.aiot.device.entity.UsageMetering;
import com.aiot.device.repository.UsageMeteringRepository;
import com.aiot.device.service.MeteringService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 计费定价与账单结算单测（Implements [T1] 计费定价与账单结算）。
 *
 * <p>覆盖：①定价命中；②缺价计 0（不抛异常）；③多 metric 合计；④零用量边界；⑤空周期边界；
 * ⑥幂等结算（重复调用结果一致且仅计费一次）。</p>
 */
@ExtendWith(MockitoExtension.class)
class BillingServiceImplTest {

    @Mock
    private UsageMeteringRepository usageMeteringRepository;

    @Mock
    private MeteringService meteringService;

    @Mock
    private BillingPricingProvider pricingProvider;

    @InjectMocks
    private BillingServiceImpl billingService;

    // ---- ①定价命中 ----

    @Test
    void computeBill_shouldPriceWhenUnitPriceHit() {
        when(usageMeteringRepository.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(List.of(usage("device.online.count", 10L)));
        when(pricingProvider.unitPriceOf("device.online.count")).thenReturn(new BigDecimal("0.50"));

        BillView view = billingService.computeBill("t-1", "2026-12");

        assertEquals("t-1", view.getTenantId());
        assertEquals("2026-12", view.getPeriod());
        assertEquals("CNY", view.getCurrency());
        assertEquals(1, view.getItems().size());
        BillView.Item item = view.getItems().get(0);
        assertEquals("device.online.count", item.getMetricKey());
        assertEquals(10L, item.getQuantity());
        assertEquals(new BigDecimal("0.50"), item.getUnitPrice());
        assertEquals(new BigDecimal("5.00"), item.getAmount());
        assertEquals(new BigDecimal("5.00"), view.getTotalAmount());
    }

    // ---- ②缺价计 0（不抛未捕获异常）----

    @Test
    void computeBill_shouldCountZeroWhenUnitPriceMissing() {
        when(usageMeteringRepository.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(List.of(usage("unknown.metric", 7L)));
        // pricingProvider 未配置该 metric → 默认返回 null（缺价路径）

        BillView view = billingService.computeBill("t-1", "2026-12");

        BillView.Item item = view.getItems().get(0);
        assertEquals("unknown.metric", item.getMetricKey());
        assertNull(item.getUnitPrice(), "缺价时单价应为 null");
        assertEquals(0, item.getAmount().compareTo(BigDecimal.ZERO), "缺价时金额应为 0");
        assertEquals(0, view.getTotalAmount().compareTo(BigDecimal.ZERO), "缺价时合计应为 0");
    }

    // ---- ③多 metric 合计 ----

    @Test
    void computeBill_shouldSumMultipleMetrics() {
        when(usageMeteringRepository.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(List.of(usage("ai.diagnosis.count", 3L), usage("device.online.count", 10L)));
        when(pricingProvider.unitPriceOf("ai.diagnosis.count")).thenReturn(new BigDecimal("1.00"));
        when(pricingProvider.unitPriceOf("device.online.count")).thenReturn(new BigDecimal("0.50"));

        BillView view = billingService.computeBill("t-1", "2026-12");

        assertEquals(2, view.getItems().size());
        assertEquals(new BigDecimal("8.00"), view.getTotalAmount(), "3×1.00 + 10×0.50 = 8.00");
    }

    // ---- ④零用量边界 ----

    @Test
    void computeBill_shouldYieldZeroAmountWhenQuantityZero() {
        when(usageMeteringRepository.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(List.of(usage("device.online.count", 0L)));
        when(pricingProvider.unitPriceOf("device.online.count")).thenReturn(new BigDecimal("0.50"));

        BillView view = billingService.computeBill("t-1", "2026-12");

        assertEquals(1, view.getItems().size());
        assertEquals(0L, view.getItems().get(0).getQuantity());
        assertEquals(0, view.getTotalAmount().compareTo(BigDecimal.ZERO));
    }

    // ---- ⑤空周期边界 ----

    @Test
    void computeBill_shouldReturnEmptyWhenNoUsage() {
        when(usageMeteringRepository.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of());

        BillView view = billingService.computeBill("t-empty", "2026-01");

        assertTrue(view.getItems().isEmpty(), "无用量时明细应为空");
        assertEquals(0, view.getTotalAmount().compareTo(BigDecimal.ZERO));
    }

    // ---- ⑥幂等结算（重复调用结果一致且仅计费一次）----

    @Test
    void settleBill_shouldBeIdempotentAndChargeOnce() {
        when(usageMeteringRepository.selectList(any(LambdaQueryWrapper.class)))
                .thenReturn(List.of(usage("device.online.count", 10L)));
        when(pricingProvider.unitPriceOf("device.online.count")).thenReturn(new BigDecimal("0.50"));
        when(meteringService.exportBilling("t-1", "2026-12")).thenReturn("AIOT EXPORT");

        String first = billingService.settleBill("t-1", "2026-12");
        String second = billingService.settleBill("t-1", "2026-12");

        assertEquals(first, second, "同一 (tenantId, period) 重复调用结果应一致");
        assertTrue(first.contains("AIOT EXPORT"), "结算单据应复用既有账单导出内容");
        assertTrue(first.contains("合计金额: 5.00"), "结算单据应含定价合计");
        // 幂等：底层的计价查询与账单导出各只发生一次
        verify(usageMeteringRepository, times(1)).selectList(any(LambdaQueryWrapper.class));
        verify(meteringService, times(1)).exportBilling("t-1", "2026-12");
        assertEquals(1, billingService.settledBillCount(), "同一幂等键仅计费一次");
    }

    private static UsageMetering usage(String metricKey, long quantity) {
        UsageMetering row = new UsageMetering();
        row.setMetricKey(metricKey);
        row.setQuantity(quantity);
        return row;
    }
}

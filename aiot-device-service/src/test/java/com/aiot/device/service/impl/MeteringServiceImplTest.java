package com.aiot.device.service.impl;

import com.aiot.device.entity.TenantQuota;
import com.aiot.device.entity.UsageMetering;
import com.aiot.device.repository.TenantQuotaRepository;
import com.aiot.device.repository.UsageMeteringRepository;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 商业化计量底座单测（Implements [T1]）。
 *
 * <p>覆盖：①用量成功累加（存在更新 / 不存在插入）；②配额越界拦截且不扣减；
 * ③配额边界（恰好等于上限通过）；④账单导出（GAP-03）。</p>
 */
@ExtendWith(MockitoExtension.class)
class MeteringServiceImplTest {

    @Mock
    private UsageMeteringRepository usageMeteringRepository;

    @Mock
    private TenantQuotaRepository tenantQuotaRepository;

    @InjectMocks
    private MeteringServiceImpl meteringService;

    // ---- ①用量成功累加 ----

    @Test
    void recordUsage_shouldAccumulateWhenRowExists() {
        UsageMetering existing = new UsageMetering();
        existing.setId("um-1");
        existing.setQuantity(10L);
        when(usageMeteringRepository.selectOne(any(LambdaQueryWrapper.class))).thenReturn(existing);

        meteringService.recordUsage("t-1", "device.online.count", "2026-12", 5L);

        assertEquals(15L, existing.getQuantity());
        verify(usageMeteringRepository).updateById(existing);
    }

    @Test
    void recordUsage_shouldInsertWhenRowAbsent() {
        when(usageMeteringRepository.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);

        meteringService.recordUsage("t-1", "device.online.count", "2026-12", 5L);

        ArgumentCaptor<UsageMetering> captor = ArgumentCaptor.forClass(UsageMetering.class);
        verify(usageMeteringRepository).insert(captor.capture());
        UsageMetering inserted = captor.getValue();
        assertEquals("t-1", inserted.getTenantId());
        assertEquals("device.online.count", inserted.getMetricKey());
        assertEquals("2026-12", inserted.getMeterPeriod());
        assertEquals(5L, inserted.getQuantity());
        verify(usageMeteringRepository, never()).updateById(any(UsageMetering.class));
    }

    @Test
    void getUsage_shouldReturnZeroWhenAbsent() {
        when(usageMeteringRepository.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);

        assertEquals(0L, meteringService.getUsage("t-1", "device.online.count", "2026-12"));
    }

    // ---- ②配额越界拦截（超配不扣减）----

    @Test
    void tryConsumeQuota_shouldRejectAndNotDeductWhenOverLimit() {
        TenantQuota quota = new TenantQuota();
        quota.setId("q-1");
        quota.setQuotaLimit(100L);
        quota.setUsed(90L);
        when(tenantQuotaRepository.selectOne(any(LambdaQueryWrapper.class))).thenReturn(quota);

        boolean ok = meteringService.tryConsumeQuota("t-1", "device.online.count", "2026-12", 20L);

        assertFalse(ok);
        assertEquals(90L, quota.getUsed());
        verify(tenantQuotaRepository, never()).updateById(any(TenantQuota.class));
    }

    @Test
    void tryConsumeQuota_shouldFailClosedWhenQuotaAbsent() {
        when(tenantQuotaRepository.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);

        assertFalse(meteringService.tryConsumeQuota("t-1", "device.online.count", "2026-12", 1L));
        verify(tenantQuotaRepository, never()).updateById(any(TenantQuota.class));
    }

    // ---- ③配额边界（恰好等于上限通过）----

    @Test
    void tryConsumeQuota_shouldPassWhenExactlyAtLimit() {
        TenantQuota quota = new TenantQuota();
        quota.setId("q-1");
        quota.setQuotaLimit(100L);
        quota.setUsed(0L);
        when(tenantQuotaRepository.selectOne(any(LambdaQueryWrapper.class))).thenReturn(quota);

        boolean ok = meteringService.tryConsumeQuota("t-1", "device.online.count", "2026-12", 100L);

        assertTrue(ok);
        assertEquals(100L, quota.getUsed());
        verify(tenantQuotaRepository).updateById(quota);
    }

    // ---- ④账单导出（GAP-03）----

    @Test
    void exportBilling_shouldRenderUsageRows() {
        UsageMetering a = new UsageMetering();
        a.setMetricKey("ai.diagnosis.count");
        a.setQuantity(3L);
        a.setUnit("call");
        UsageMetering b = new UsageMetering();
        b.setMetricKey("device.online.count");
        b.setQuantity(7L);
        b.setUnit("count");
        when(usageMeteringRepository.selectList(any(LambdaQueryWrapper.class))).thenReturn(List.of(a, b));

        String text = meteringService.exportBilling("t-1", "2026-12");

        assertTrue(text.contains("租户: t-1"));
        assertTrue(text.contains("周期: 2026-12"));
        assertTrue(text.contains("ai.diagnosis.count"));
        assertTrue(text.contains("device.online.count"));
        assertTrue(text.contains("合计用量: 10"));
    }
}

package com.aiot.device.service.impl;

import com.aiot.device.metrics.TenantActivationMetrics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 租户激活事件埋点单测（Implements [T3]，对齐 GAP-04）。
 *
 * <p>覆盖：①仅设备接入不激活；②仅命令闭环不激活；③两者齐全激活；④重复上报每租户至多 +1；
 * ⑤并发去重（多线程并发上报两判据，计数器仅 +1）；⑥空白 tenantId 忽略。</p>
 */
@ExtendWith(MockitoExtension.class)
class TenantActivationServiceTest {

    @Mock
    private TenantActivationMetrics metrics;

    @InjectMocks
    private TenantActivationServiceImpl service;

    // ---- ①仅设备接入不激活 ----

    @Test
    void onlyDeviceProvisioned_shouldNotActivate() {
        service.markDeviceProvisioned("t-device-only");

        assertFalse(service.isActivated("t-device-only"));
        verify(metrics, never()).markActivated();
    }

    // ---- ②仅命令闭环不激活 ----

    @Test
    void onlyCommandLoopClosed_shouldNotActivate() {
        service.markCommandLoopClosed("t-command-only");

        assertFalse(service.isActivated("t-command-only"));
        verify(metrics, never()).markActivated();
    }

    // ---- ③两者齐全激活 ----

    @Test
    void bothCriteriaPresent_shouldActivate() {
        service.markDeviceProvisioned("t-both");
        service.markCommandLoopClosed("t-both");

        assertTrue(service.isActivated("t-both"));
        verify(metrics, times(1)).markActivated();
    }

    // ---- ④重复上报每租户至多 +1 ----

    @Test
    void duplicateReports_shouldCountAtMostOnce() {
        service.markDeviceProvisioned("t-dup");
        service.markDeviceProvisioned("t-dup");
        service.markCommandLoopClosed("t-dup");
        service.markCommandLoopClosed("t-dup");
        service.markDeviceProvisioned("t-dup");
        service.markCommandLoopClosed("t-dup");

        assertTrue(service.isActivated("t-dup"));
        verify(metrics, times(1)).markActivated();
    }

    // ---- ⑤并发去重（每租户至多 +1）----

    @Test
    void concurrentReports_shouldCountExactlyOnce() throws Exception {
        final int threads = 32;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                tasks.add(() -> {
                    service.markDeviceProvisioned("t-concurrent");
                    service.markCommandLoopClosed("t-concurrent");
                    return null;
                });
            }
            for (Future<Void> future : pool.invokeAll(tasks)) {
                future.get();
            }
        } finally {
            pool.shutdownNow();
        }

        assertTrue(service.isActivated("t-concurrent"));
        verify(metrics, times(1)).markActivated();
    }

    // ---- ⑥空白 tenantId 忽略 ----

    @Test
    void blankTenantId_shouldBeIgnored() {
        service.markDeviceProvisioned(null);
        service.markDeviceProvisioned(" ");
        service.markCommandLoopClosed(null);

        assertFalse(service.isActivated(null));
        assertFalse(service.isActivated(" "));
        verify(metrics, never()).markActivated();
    }
}

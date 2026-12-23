package com.aiot.device.service.impl;

import com.aiot.device.metrics.TenantActivationMetrics;
import com.aiot.device.service.TenantActivationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 租户激活事件埋点实现（Implements [T3]，对齐 GAP-04）。
 *
 * <p>以「位掩码」记录每个租户的两个判据（首台设备接入 / 首条命令闭环）。使用
 * {@link ConcurrentHashMap#compute} 的原子重映射保证：<b>仅当本次调用把状态由「未齐全」
 * 跃迁为「齐全」时</b>才触发一次 {@link TenantActivationMetrics#markActivated()}，
 * 从而实现「每租户至多 +1」的幂等语义（含并发去重）。</p>
 *
 * <p>可关停：{@code aiot.growth.activation.enabled}（默认开启）。埋点异常一律吞掉并降级为日志，
 * 不向调用方抛出，保证不影响主链路。</p>
 */
@Slf4j
@Service
public class TenantActivationServiceImpl implements TenantActivationService {

    /** 位标记：首台设备接入。 */
    static final int DEVICE_PROVISIONED = 1;

    /** 位标记：首条命令闭环（desired→ack→影子收敛）。 */
    static final int COMMAND_LOOP_CLOSED = 2;

    /** 两个判据齐全 = 已激活。 */
    static final int ACTIVATED = DEVICE_PROVISIONED | COMMAND_LOOP_CLOSED;

    private final ConcurrentHashMap<String, Integer> states = new ConcurrentHashMap<>();

    private final TenantActivationMetrics metrics;

    /** 埋点可关停开关（默认开启）；关闭后仅为空操作，不影响业务正确性。 */
    @Value("${aiot.growth.activation.enabled:true}")
    private boolean enabled = true;

    public TenantActivationServiceImpl(TenantActivationMetrics metrics) {
        this.metrics = metrics;
    }

    // Implements [T3] 首台设备接入上报（幂等）
    @Override
    public void markDeviceProvisioned(String tenantId) {
        markFlag(tenantId, DEVICE_PROVISIONED);
    }

    // Implements [T3] 首条命令闭环上报（幂等）
    @Override
    public void markCommandLoopClosed(String tenantId) {
        markFlag(tenantId, COMMAND_LOOP_CLOSED);
    }

    @Override
    public boolean isActivated(String tenantId) {
        return StringUtils.hasText(tenantId) && states.getOrDefault(tenantId, 0) == ACTIVATED;
    }

    private void markFlag(String tenantId, int bit) {
        if (!enabled || !StringUtils.hasText(tenantId)) {
            return;
        }
        try {
            states.compute(tenantId, (key, current) -> {
                int currentMask = current == null ? 0 : current;
                int nextMask = currentMask | bit;
                // 每租户至多 +1：仅当本次为「补齐激活位」的状态跃迁（未齐全 → 齐全）时计数。
                // concurrentHashMap.compute 对同一 key 原子执行，故并发下也只跃迁一次。
                if (currentMask != ACTIVATED && nextMask == ACTIVATED) {
                    if (metrics != null) {
                        metrics.markActivated();
                    }
                    log.info("Tenant activated, tenantId={}, criteria=firstDeviceProvisionedAndCommandLoopClosed",
                            key);
                }
                return nextMask;
            });
        } catch (Exception ex) {
            // 埋点异常不中断主链路（可关停、best-effort）
            log.warn("Tenant activation instrumentation failed, tenantId={}", tenantId, ex);
        }
    }
}

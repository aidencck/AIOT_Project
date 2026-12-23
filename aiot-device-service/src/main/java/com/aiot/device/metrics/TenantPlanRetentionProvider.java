package com.aiot.device.metrics;

import com.aiot.device.entity.TenantPlan;
import com.aiot.device.repository.TenantPlanRepository;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 默认租户留存来源（Implements [T3]，GAP-04 留存段）：从订阅事实源 {@code tenant_plan} 计算续约率计数。
 *
 * <p>口径（零 DDL，仅查询既有表）：</p>
 * <ul>
 *     <li>分母 total = {@code status=1} 的有效套餐记录数（有效套餐租户总数）；</li>
 *     <li>分子 notExpired = 有效套餐中未过期者（{@code effective_to} 为空或 {@code >= now}）。</li>
 * </ul>
 *
 * <p>查询失败（如 DB 不可达）时 fail-open 返回 {@link TenantRetentionProvider.Counts#empty()}，
 * 由指标侧兜底为 0 速率并记录告警日志。</p>
 */
@Slf4j
@Component
public class TenantPlanRetentionProvider implements TenantRetentionProvider {

    /** 套餐生效状态（与 {@code tenant_plan.status} 约定一致：1-生效 0-停用）。 */
    private static final int STATUS_ACTIVE = 1;

    private final TenantPlanRepository tenantPlanRepository;

    public TenantPlanRetentionProvider(TenantPlanRepository tenantPlanRepository) {
        this.tenantPlanRepository = tenantPlanRepository;
    }

    @Override
    public Counts counts() {
        try {
            LambdaQueryWrapper<TenantPlan> totalWrapper = new LambdaQueryWrapper<>();
            totalWrapper.eq(TenantPlan::getStatus, STATUS_ACTIVE);
            long total = nz(tenantPlanRepository.selectCount(totalWrapper));

            LocalDateTime now = LocalDateTime.now();
            LambdaQueryWrapper<TenantPlan> notExpiredWrapper = new LambdaQueryWrapper<>();
            notExpiredWrapper.eq(TenantPlan::getStatus, STATUS_ACTIVE)
                    .and(w -> w.isNull(TenantPlan::getEffectiveTo)
                            .or()
                            .ge(TenantPlan::getEffectiveTo, now));
            long notExpired = nz(tenantPlanRepository.selectCount(notExpiredWrapper));

            return new Counts(notExpired, total);
        } catch (Exception ex) {
            // fail-open：缺失/异常时返回空快照，避免影响抓取线程
            log.warn("Failed to compute tenant retention counts for tenant_retention_rate, fail-open to 0", ex);
            return Counts.empty();
        }
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }
}

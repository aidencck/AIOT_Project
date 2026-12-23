package com.aiot.device.service.impl;

import com.aiot.device.entity.TenantQuota;
import com.aiot.device.entity.UsageMetering;
import com.aiot.device.repository.TenantQuotaRepository;
import com.aiot.device.repository.UsageMeteringRepository;
import com.aiot.device.service.MeteringService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 商业化计量底座实现（Implements [T1]，GAP-01/02/03）。
 *
 * <p>依赖仓储层（{@link UsageMeteringRepository} / {@link TenantQuotaRepository}），
 * 不直接依赖 mapper（满足 aiot-device-service 架构分层约束）。</p>
 */
@Service
public class MeteringServiceImpl implements MeteringService {

    private final UsageMeteringRepository usageMeteringRepository;
    private final TenantQuotaRepository tenantQuotaRepository;

    public MeteringServiceImpl(UsageMeteringRepository usageMeteringRepository,
                               TenantQuotaRepository tenantQuotaRepository) {
        this.usageMeteringRepository = usageMeteringRepository;
        this.tenantQuotaRepository = tenantQuotaRepository;
    }

    // Implements [T1] 幂等累加：存在则 quantity += delta，不存在则插入
    @Override
    @Transactional(rollbackFor = Exception.class, readOnly = false)
    public void recordUsage(String tenantId, String metricKey, String period, long delta) {
        UsageMetering existing = selectUsage(tenantId, metricKey, period);
        if (existing == null) {
            UsageMetering row = new UsageMetering();
            row.setTenantId(tenantId);
            row.setMetricKey(metricKey);
            row.setMeterPeriod(period);
            row.setQuantity(delta);
            usageMeteringRepository.insert(row);
            return;
        }
        long current = existing.getQuantity() == null ? 0L : existing.getQuantity();
        existing.setQuantity(current + delta);
        usageMeteringRepository.updateById(existing);
    }

    // Implements [T1] 用量查询：无记录返回 0
    @Override
    public long getUsage(String tenantId, String metricKey, String period) {
        UsageMetering row = selectUsage(tenantId, metricKey, period);
        return row == null || row.getQuantity() == null ? 0L : row.getQuantity();
    }

    // Implements [T1] 配额拦截：超配返回 false 且不扣减；未配置配额 fail-closed
    @Override
    @Transactional(rollbackFor = Exception.class, readOnly = false)
    public boolean tryConsumeQuota(String tenantId, String quotaKey, String period, long amount) {
        TenantQuota quota = selectQuota(tenantId, quotaKey, period);
        if (quota == null) {
            return false;
        }
        long limit = quota.getQuotaLimit() == null ? 0L : quota.getQuotaLimit();
        long used = quota.getUsed() == null ? 0L : quota.getUsed();
        // 超过上限（严格大于）：拒绝，不扣减
        if (used + amount > limit) {
            return false;
        }
        quota.setUsed(used + amount);
        tenantQuotaRepository.updateById(quota);
        return true;
    }

    // Implements [T1] 账单导出（GAP-03）：输出该租户该周期用量明细文本
    @Override
    public String exportBilling(String tenantId, String period) {
        LambdaQueryWrapper<UsageMetering> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UsageMetering::getTenantId, tenantId)
                .eq(UsageMetering::getMeterPeriod, period)
                .orderByAsc(UsageMetering::getMetricKey);
        List<UsageMetering> rows = usageMeteringRepository.selectList(wrapper);

        StringBuilder sb = new StringBuilder();
        sb.append("AIOT Cloud 账单导出\n");
        sb.append("租户: ").append(tenantId).append('\n');
        sb.append("周期: ").append(period).append('\n');
        sb.append("----------------------------------------\n");
        sb.append(String.format("%-28s %12s %-8s%n", "metric_key", "quantity", "unit"));
        long total = 0L;
        for (UsageMetering row : rows) {
            long quantity = row.getQuantity() == null ? 0L : row.getQuantity();
            total += quantity;
            sb.append(String.format("%-28s %12d %-8s%n",
                    row.getMetricKey(), quantity, row.getUnit() == null ? "-" : row.getUnit()));
        }
        sb.append("----------------------------------------\n");
        sb.append("条目数: ").append(rows.size()).append(" · 合计用量: ").append(total).append('\n');
        return sb.toString();
    }

    private UsageMetering selectUsage(String tenantId, String metricKey, String period) {
        LambdaQueryWrapper<UsageMetering> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UsageMetering::getTenantId, tenantId)
                .eq(UsageMetering::getMetricKey, metricKey)
                .eq(UsageMetering::getMeterPeriod, period);
        return usageMeteringRepository.selectOne(wrapper);
    }

    private TenantQuota selectQuota(String tenantId, String quotaKey, String period) {
        LambdaQueryWrapper<TenantQuota> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TenantQuota::getTenantId, tenantId)
                .eq(TenantQuota::getQuotaKey, quotaKey)
                .eq(TenantQuota::getPeriod, period);
        return tenantQuotaRepository.selectOne(wrapper);
    }
}

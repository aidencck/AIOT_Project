package com.aiot.device.metrics;

import com.aiot.device.repository.TenantRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 默认租户总数来源（Implements [T3]）：从租户主数据表 {@code tenant} 计数。
 *
 * <p>{@code tenant} 为平台级主数据（不在多租户行级拦截范围），计数即全平台租户总数。
 * 计数失败（如 DB 不可达）时 fail-open 返回 0，由指标侧兜底为 0 速率并记录告警日志。</p>
 */
@Slf4j
@Component
public class TenantRepositoryTotalProvider implements TenantTotalProvider {

    private final TenantRepository tenantRepository;

    public TenantRepositoryTotalProvider(TenantRepository tenantRepository) {
        this.tenantRepository = tenantRepository;
    }

    @Override
    public long totalTenants() {
        try {
            Long count = tenantRepository.selectCount(null);
            return count == null ? 0L : count;
        } catch (Exception ex) {
            // fail-open：缺失时返回 0，避免影响抓取线程
            log.warn("Failed to count tenants for tenant_activation_rate, fail-open to 0", ex);
            return 0L;
        }
    }
}

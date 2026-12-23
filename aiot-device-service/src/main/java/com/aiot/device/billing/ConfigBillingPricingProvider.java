package com.aiot.device.billing;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;

/**
 * 默认计费定价来源（Implements [T1] 计费定价与账单结算）：从配置映射读取单价。
 *
 * <p>单价来源 = 非敏感配置 {@code aiot.billing.unit-price.<metricKey>}（application.yml）。直接以
 * {@link Environment#getProperty(String)} 按「完整属性键」读取，从而正确支持含 {@code .} 的 metricKey
 * （如 {@code aiot.billing.unit-price.device.online.count}）。</p>
 *
 * <p><b>fail-soft</b>：未配置或值非法（非数字）一律返回 {@code null}，由 {@code BillingServiceImpl} 按
 * 「该 metric 计 0」处理并打日志，绝不抛未捕获异常阻断计价。</p>
 */
@Slf4j
@Component
public class ConfigBillingPricingProvider implements BillingPricingProvider {

    /** 单价配置前缀（完整键 = 前缀 + metricKey）。 */
    public static final String UNIT_PRICE_PREFIX = "aiot.billing.unit-price.";

    private final Environment environment;

    public ConfigBillingPricingProvider(Environment environment) {
        this.environment = environment;
    }

    @Override
    public BigDecimal unitPriceOf(String metricKey) {
        if (!StringUtils.hasText(metricKey) || environment == null) {
            return null;
        }
        String raw = environment.getProperty(UNIT_PRICE_PREFIX + metricKey);
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException ex) {
            // fail-soft：非法单价视为未配置，交由调用方按计 0 处理（不抛异常）
            log.warn("Invalid billing unit price value '{}' for metricKey={}, treat as unconfigured (amount=0)",
                    raw, metricKey);
            return null;
        }
    }
}

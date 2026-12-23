package com.aiot.device.billing;

import java.math.BigDecimal;

/**
 * 计费定价来源（SPI，可剥离边界 / 可替换）。
 *
 * <p>把「单价从哪来」与「如何计价」解耦：当前默认实现
 * {@link ConfigBillingPricingProvider} 从配置映射 {@code aiot.billing.unit-price.<metricKey>} 读取；
 * 后续若改为 DB 计价（套餐/阶梯价），仅需替换本 SPI 的实现，不动 {@code BillingService}。</p>
 *
 * <p><b>契约</b>：命中返回单价；<b>未配置 / 非法一律返回 {@code null}</b>（由调用方按「该 metric 计 0」
 * 处理），实现<b>不得</b>抛异常污染计价主链路。</p>
 */
@FunctionalInterface
public interface BillingPricingProvider {

    /**
     * 返回计量维度 {@code metricKey} 的单价（每单位价格）。
     *
     * @param metricKey 计量维度键，如 device.online.count
     * @return 已配置单价；未配置或非法时返回 {@code null}
     */
    BigDecimal unitPriceOf(String metricKey);
}

package com.aiot.device.service.impl;

import com.aiot.device.billing.BillView;
import com.aiot.device.billing.BillingPricingProvider;
import com.aiot.device.entity.UsageMetering;
import com.aiot.device.repository.UsageMeteringRepository;
import com.aiot.device.service.BillingService;
import com.aiot.device.service.MeteringService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 计费定价与账单结算实现（Implements [T1]）。
 *
 * <p>依赖仓储层 {@link UsageMeteringRepository}（不直接依赖 mapper，满足分层约束）与可替换定价来源
 * {@link BillingPricingProvider}；复用既有 {@link MeteringService#exportBilling} 提供的用量文本，
 * 保持既有计量契约不变。</p>
 *
 * <p><b>幂等结算</b>：以 {@link ConcurrentHashMap#computeIfAbsent} 以 {@code (tenantId|period)} 为幂等键缓存
 * 结算文本——对同一键映射函数至多执行一次（原子），从而「重复调用结果一致且不重复计费」。</p>
 */
@Slf4j
@Service
public class BillingServiceImpl implements BillingService {

    private final UsageMeteringRepository usageMeteringRepository;
    private final MeteringService meteringService;
    private final BillingPricingProvider pricingProvider;

    /** 币种（非敏感配置，缺省 CNY）。字段初始化保证脱离 Spring 的单测下仍为 CNY。 */
    @Value("${aiot.billing.currency:CNY}")
    private String currency = "CNY";

    /** 进程内幂等键：{@code tenantId|period} → 已结算单据文本（保证同一键至多计算一次）。 */
    private final Map<String, String> settledBills = new ConcurrentHashMap<>();

    public BillingServiceImpl(UsageMeteringRepository usageMeteringRepository,
                              MeteringService meteringService,
                              BillingPricingProvider pricingProvider) {
        this.usageMeteringRepository = usageMeteringRepository;
        this.meteringService = meteringService;
        this.pricingProvider = pricingProvider;
    }

    // Implements [T1] 计费定价与账单结算：用量 × 单价 → 明细 + 合计
    @Override
    public BillView computeBill(String tenantId, String period) {
        BillView view = new BillView();
        view.setTenantId(tenantId);
        view.setPeriod(period);
        view.setCurrency(currency == null ? "CNY" : currency);

        List<UsageMetering> rows = selectUsageRows(tenantId, period);
        List<BillView.Item> items = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (UsageMetering row : rows) {
            long quantity = row.getQuantity() == null ? 0L : row.getQuantity();
            BigDecimal unitPrice = pricingProvider == null ? null : pricingProvider.unitPriceOf(row.getMetricKey());

            BigDecimal amount;
            if (unitPrice == null) {
                // 缺价：该 metric 计 0，并打日志标记；绝不抛出未捕获异常
                amount = BigDecimal.ZERO;
                log.warn("No billing unit price configured for metricKey={} (tenantId={}, period={}), amount=0",
                        row.getMetricKey(), tenantId, period);
            } else {
                amount = unitPrice.multiply(BigDecimal.valueOf(quantity));
            }
            total = total.add(amount);

            BillView.Item item = new BillView.Item();
            item.setMetricKey(row.getMetricKey());
            item.setQuantity(quantity);
            item.setUnitPrice(unitPrice);
            item.setAmount(amount);
            items.add(item);
        }
        view.setItems(items);
        view.setTotalAmount(total);
        return view;
    }

    // Implements [T1] 幂等结算：同一 (tenantId, period) 至多计费一次且结果一致
    @Override
    public String settleBill(String tenantId, String period) {
        String idempotencyKey = tenantId + "|" + period;
        // computeIfAbsent 对同一键原子执行映射函数至多一次：重复调用命中缓存，不重复计价/导出
        return settledBills.computeIfAbsent(idempotencyKey, key -> buildSettlementText(tenantId, period));
    }

    /** 已结算的幂等键数量（供单测/巡检证明同一 (tenantId, period) 仅计费一次）。 */
    public int settledBillCount() {
        return settledBills.size();
    }

    private String buildSettlementText(String tenantId, String period) {
        BillView view = computeBill(tenantId, period);
        String export = meteringService == null ? "" : meteringService.exportBilling(tenantId, period);

        StringBuilder sb = new StringBuilder();
        sb.append(export);
        sb.append("\n=== 计费结算单 ===\n");
        sb.append(String.format("%-28s %12s %12s %14s%n", "metric_key", "quantity", "unit_price", "amount"));
        for (BillView.Item item : view.getItems()) {
            sb.append(String.format("%-28s %12d %12s %14s%n",
                    item.getMetricKey(),
                    item.getQuantity(),
                    item.getUnitPrice() == null ? "-" : item.getUnitPrice().toPlainString(),
                    item.getAmount().toPlainString()));
        }
        sb.append(String.format("币种: %s · 合计金额: %s%n", view.getCurrency(), view.getTotalAmount().toPlainString()));
        return sb.toString();
    }

    private List<UsageMetering> selectUsageRows(String tenantId, String period) {
        LambdaQueryWrapper<UsageMetering> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(UsageMetering::getTenantId, tenantId)
                .eq(UsageMetering::getMeterPeriod, period)
                .orderByAsc(UsageMetering::getMetricKey);
        List<UsageMetering> rows = usageMeteringRepository.selectList(wrapper);
        return rows == null ? List.of() : rows;
    }
}

package com.aiot.rule.notify;

import com.aiot.rule.model.AuditRecord;
import com.aiot.rule.repository.OpsRecordRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 通知中心分发器：通道选择 + 失败重试 + 链路审计 + 触达度量。
 * Implements [AC-Notify]：通知链路可追踪（每次投递写审计记录），失败按配置重试。
 * Implements [AC-P0-06]：告警触达埋点（时延 Timer + 成功率 Counter），
 * 覆盖成功与投递失败路径，供 P95≤60s / 成功率≥99% 的 SLI 观测。
 */
@Slf4j
@Service
public class NotificationDispatchService {

    private final Map<String, NotificationChannel> channels;
    private final OpsRecordRepository opsRecordRepository;
    private final MeterRegistry meterRegistry;

    @Value("${aiot.rule.action.notify.default-channel:WECOM}")
    private String defaultChannel;

    @Value("${aiot.rule.action.notify.max-attempts:3}")
    private int maxAttempts;

    @Value("${aiot.rule.action.notify.retry-backoff-ms:500}")
    private long retryBackoffMs;

    public NotificationDispatchService(List<NotificationChannel> channels,
                                       OpsRecordRepository opsRecordRepository,
                                       MeterRegistry meterRegistry) {
        Map<String, NotificationChannel> registry = new LinkedHashMap<>();
        for (NotificationChannel channel : channels) {
            registry.put(channel.type().toUpperCase(), channel);
        }
        this.channels = registry;
        this.opsRecordRepository = opsRecordRepository;
        this.meterRegistry = meterRegistry;
    }

    /**
     * 分发通知：选择通道 → 最多 {@code max-attempts} 次尝试（间隔 {@code retry-backoff-ms}）→ 写审计。
     * 任何路径都返回 {@link NotificationResult}，不向上抛异常。
     * Implements [AC-P0-06]：dispatch 全程计时，成功/失败均计入触达指标。
     */
    public NotificationResult dispatch(NotificationMessage message) {
        long startNanos = System.nanoTime();
        String channelType = resolveChannelType(message);
        NotificationChannel channel = channels.get(channelType);
        if (channel == null) {
            return finish(recordAudit(NotificationResult.failure(channelType, 0, "未知通知通道: " + channelType), message), startNanos);
        }
        if (!channel.enabled()) {
            return finish(recordAudit(NotificationResult.failure(channelType, 0, "通知通道未启用: " + channelType), message), startNanos);
        }

        int attempts = 0;
        String lastError = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            attempts = attempt;
            NotificationResult result = channel.send(message.withChannel(channelType));
            if (result.isSuccess()) {
                return finish(recordAudit(NotificationResult.success(channelType, attempts), message), startNanos);
            }
            lastError = result.getErrorMessage();
            if (attempt < maxAttempts) {
                sleepBeforeRetry(attempt);
            }
        }
        return finish(recordAudit(NotificationResult.failure(channelType, attempts, lastError), message), startNanos);
    }

    /**
     * Implements [AC-P0-06]：按 dispatch 结束结果记录触达时延与成功率，然后原样返回结果
     * （不改变返回语义、不吞异常：仅做观测埋点）。
     */
    private NotificationResult finish(NotificationResult result, long startNanos) {
        recordDeliveryMetrics(result.isSuccess(), System.nanoTime() - startNanos);
        return result;
    }

    /**
     * Implements [AC-P0-06]：告警触达埋点——时延 Timer（P95≤60s）+ 结果计数 Counter（成功率≥99%）。
     * 成功与失败路径均驱动计数；口径与命名对齐 aiot.ai.persistence.* / aiot.stream.* 既有范式。
     */
    private void recordDeliveryMetrics(boolean success, long durationNanos) {
        String result = success ? "success" : "failure";
        Counter.builder("aiot.alert.notify.delivery.total")
                .description("告警通知触达投递计数（按结果）")
                .tag("result", result)
                .register(meterRegistry)
                .increment();
        Timer.builder("aiot.alert.notify.delivery.latency")
                .description("告警通知触达投递耗时（SLI：P95<=60s）")
                .tag("result", result)
                .register(meterRegistry)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    private String resolveChannelType(NotificationMessage message) {
        if (message != null && StringUtils.hasText(message.getChannel())) {
            return message.getChannel().trim().toUpperCase();
        }
        return StringUtils.hasText(defaultChannel) ? defaultChannel.trim().toUpperCase() : WeComRobotNotificationChannel.TYPE;
    }

    private void sleepBeforeRetry(int attempt) {
        if (retryBackoffMs <= 0) {
            return;
        }
        try {
            Thread.sleep(retryBackoffMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("通知重试等待被中断, attempt={}", attempt);
        }
    }

    private NotificationResult recordAudit(NotificationResult result, NotificationMessage message) {
        try {
            AuditRecord audit = AuditRecord.builder()
                    .auditId(UUID.randomUUID().toString())
                    .eventType(result.isSuccess() ? "NOTIFICATION_SENT" : "NOTIFICATION_FAILED")
                    .operator("system")
                    .targetId(message == null ? null : message.getRuleId())
                    .details(buildDetails(result, message))
                    .traceId(MDC.get("traceId"))
                    .createdAt(System.currentTimeMillis())
                    .build();
            opsRecordRepository.saveAudit(audit);
        } catch (Exception e) {
            // 审计失败不得影响通知结果返回
            log.warn("通知审计写入失败, channel={}", result.getChannel(), e);
        }
        if (result.isSuccess()) {
            log.info("通知投递成功, channel={}, attempts={}, ruleId={}, eventId={}",
                    result.getChannel(), result.getAttempts(),
                    message == null ? null : message.getRuleId(),
                    message == null ? null : message.getEventId());
        } else {
            log.warn("通知投递失败, channel={}, attempts={}, ruleId={}, eventId={}, error={}",
                    result.getChannel(), result.getAttempts(),
                    message == null ? null : message.getRuleId(),
                    message == null ? null : message.getEventId(),
                    result.getErrorMessage());
        }
        return result;
    }

    private String buildDetails(NotificationResult result, NotificationMessage message) {
        StringBuilder sb = new StringBuilder();
        sb.append("channel=").append(result.getChannel())
                .append(", attempts=").append(result.getAttempts());
        if (message != null && StringUtils.hasText(message.getEventId())) {
            sb.append(", eventId=").append(message.getEventId());
        }
        if (message != null && StringUtils.hasText(message.getDeviceId())) {
            sb.append(", deviceId=").append(message.getDeviceId());
        }
        if (!result.isSuccess() && StringUtils.hasText(result.getErrorMessage())) {
            sb.append(", error=").append(result.getErrorMessage());
        }
        return sb.toString();
    }
}

package com.aiot.rule.service;

import com.aiot.common.dto.ai.AiDiagnosisRequest;
import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.rule.model.RuleDefinition;
import com.aiot.rule.notify.NotificationDispatchService;
import com.aiot.rule.notify.NotificationMessage;
import com.aiot.rule.notify.NotificationResult;
import com.aiot.rule.security.WebhookUrlValidator;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;

@Slf4j
@Component
public class RuleActionExecutor {

    private final ObjectMapper objectMapper;
    private final OpsClosureService opsClosureService;
    private final AiDiagnosisService aiDiagnosisService;
    private final Executor executor;
    private final WebhookUrlValidator webhookUrlValidator;
    private final NotificationDispatchService notificationDispatchService;
    // 禁用自动重定向，防止 SSRF 通过 3xx 跳转到内网/元数据地址绕过校验
    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Value("${aiot.rule.action.webhook.timeout-ms:2000}")
    private long webhookTimeoutMs;

    public RuleActionExecutor(ObjectMapper objectMapper,
                              OpsClosureService opsClosureService,
                              AiDiagnosisService aiDiagnosisService,
                              @Qualifier("applicationTaskExecutor") Executor executor,
                              WebhookUrlValidator webhookUrlValidator,
                              NotificationDispatchService notificationDispatchService) {
        this.objectMapper = objectMapper;
        this.opsClosureService = opsClosureService;
        this.aiDiagnosisService = aiDiagnosisService;
        this.executor = executor;
        this.webhookUrlValidator = webhookUrlValidator;
        this.notificationDispatchService = notificationDispatchService;
    }

    public void execute(RuleDefinition rule, DeviceEvent event) {
        String actionType = StringUtils.hasText(rule.getActionType()) ? rule.getActionType().trim().toUpperCase() : "ALERT_LOG";
        if ("WEBHOOK_POST".equals(actionType)) {
            executeWebhook(rule, event);
            return;
        }
        if ("ALARM_CREATE".equals(actionType)) {
            executeAlarmCreate(rule, event);
            return;
        }
        if ("AI_DIAGNOSE".equals(actionType)) {
            executeAiDiagnosis(rule, event);
            return;
        }
        // Implements [AC-Notify]：规则命中后经通知中心下发真实通道（短信/企业微信/邮件）
        if ("NOTIFY".equals(actionType)) {
            executeNotify(rule, event);
            return;
        }
        executeAlertLog(rule, event);
    }

    private void executeAlertLog(RuleDefinition rule, DeviceEvent event) {
        log.info("Rule action ALERT_LOG, ruleId={}, eventId={}, eventType={}, deviceId={}, payload={}",
                rule.getRuleId(), event.getEventId(), event.getEventType(), event.getDeviceId(), rule.getActionPayload());
        // Backward compatible: 旧规则未声明 ALARM_CREATE 时，也自动进入告警-工单闭环。
        opsClosureService.createAlarmAndWorkOrder(rule, event, rule.getActionPayload());
    }

    private void executeAlarmCreate(RuleDefinition rule, DeviceEvent event) {
        opsClosureService.createAlarmAndWorkOrder(rule, event, rule.getActionPayload());
        log.info("Rule action ALARM_CREATE done, ruleId={}, eventId={}, eventType={}, deviceId={}",
                rule.getRuleId(), event.getEventId(), event.getEventType(), event.getDeviceId());
    }

    private void executeAiDiagnosis(RuleDefinition rule, DeviceEvent event) {
        String sceneType = mapSceneType(event.getEventType());
        if (sceneType == null) {
            return;
        }
        AiDiagnosisRequest request = new AiDiagnosisRequest();
        request.setDeviceId(event.getDeviceId());
        request.setEventId(event.getEventId());
        request.setSceneType(sceneType);
        executor.execute(() -> {
            try {
                aiDiagnosisService.diagnose(request);
            } catch (Exception e) {
                log.warn("AI 诊断异步执行失败, deviceId={}", event.getDeviceId(), e);
            }
        });
    }

    private String mapSceneType(DeviceEventType eventType) {
        if (eventType == null) {
            return null;
        }
        return switch (eventType) {
            case DEVICE_OFFLINE -> "OFFLINE_FLAP";
            case SHADOW_DESIRED_UPDATED, SHADOW_REPORTED_UPDATED -> "SHADOW_DIFF";
            case DEVICE_PROVISION_FAILED, DEVICE_PROVISION_REJECTED -> "PROVISION_FAILURE";
            default -> null;
        };
    }

    /**
     * Implements [AC-Notify]：解析规则动作载荷中的通知参数（channel/title/content），
     * 经通知中心分发；分发器内置失败重试与链路审计，此处仅记录最终结果并输出可观测日志。
     */
    private void executeNotify(RuleDefinition rule, DeviceEvent event) {
        NotificationMessage message = buildNotificationMessage(rule, event);
        NotificationResult result = notificationDispatchService.dispatch(message);
        if (result.isSuccess()) {
            log.info("Rule action NOTIFY success, ruleId={}, eventId={}, channel={}, attempts={}",
                    rule.getRuleId(), event.getEventId(), result.getChannel(), result.getAttempts());
        } else {
            // 分发失败为准静默路径（NotificationDispatchService 契约：不向上抛异常以维持 Stream 消费语义）。
            // 升级为 error 并显式标注失败类别，供告警收敛与排障区分「通道未启用 / 未知通道 / 发送失败」。
            log.error("Rule action NOTIFY failed, reason={}, ruleId={}, eventId={}, channel={}, attempts={}, error={}",
                    classifyFailureReason(result), rule.getRuleId(), event.getEventId(),
                    result.getChannel(), result.getAttempts(), result.getErrorMessage());
        }
    }

    /**
     * 归类分发失败原因：{@code attempts == 0} 表示尚未真正发起发送（通道未启用 / 未知通道），
     * 其余为已尝试发送但最终失败（SEND_FAILED）。
     */
    private String classifyFailureReason(NotificationResult result) {
        if (result.getAttempts() <= 0) {
            String error = result.getErrorMessage();
            if (error != null && error.contains("未启用")) {
                return "CHANNEL_DISABLED";
            }
            if (error != null && error.contains("未知通知通道")) {
                return "UNKNOWN_CHANNEL";
            }
        }
        return "SEND_FAILED";
    }

    private NotificationMessage buildNotificationMessage(RuleDefinition rule, DeviceEvent event) {
        String channel = null;
        String title = null;
        String content = null;
        String rawPayload = rule.getActionPayload();
        if (StringUtils.hasText(rawPayload)) {
            String payload = rawPayload.trim();
            if (payload.startsWith("{")) {
                try {
                    Map<?, ?> map = objectMapper.readValue(payload, Map.class);
                    channel = asText(map.get("channel"));
                    title = asText(map.get("title"));
                    content = asText(map.get("content"));
                } catch (Exception e) {
                    log.warn("Rule NOTIFY 载荷解析失败，使用事件兜底内容, ruleId={}", rule.getRuleId());
                }
            } else {
                content = payload;
            }
        }
        if (!StringUtils.hasText(content)) {
            content = "规则命中告警: ruleId=" + rule.getRuleId()
                    + ", eventType=" + event.getEventType()
                    + ", deviceId=" + event.getDeviceId();
        }
        return NotificationMessage.builder()
                .channel(channel)
                .title(title == null ? "AIoT 规则告警" : title)
                .content(content)
                .ruleId(rule.getRuleId())
                .eventId(event.getEventId())
                .deviceId(event.getDeviceId())
                .traceId(MDC.get("traceId"))
                .build();
    }

    private String asText(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private void executeWebhook(RuleDefinition rule, DeviceEvent event) {
        String rawPayload = rule.getActionPayload();
        if (!StringUtils.hasText(rawPayload)) {
            log.warn("Rule WEBHOOK_POST skipped: empty payload, ruleId={}", rule.getRuleId());
            return;
        }
        String url = extractUrl(rawPayload);
        if (!StringUtils.hasText(url)) {
            log.warn("Rule WEBHOOK_POST skipped: invalid payload url, ruleId={}", rule.getRuleId());
            return;
        }
        // SSRF 防护：发起外发请求前校验目标 URL，非法则拒绝并跳过
        try {
            webhookUrlValidator.validate(url);
        } catch (IllegalArgumentException e) {
            log.warn("Rule WEBHOOK_POST skipped: unsafe url rejected, ruleId={}, reason={}",
                    rule.getRuleId(), e.getMessage());
            return;
        }
        try {
            Map<String, Object> body = new HashMap<>();
            body.put("ruleId", rule.getRuleId());
            body.put("event", event);
            String requestBody = objectMapper.writeValueAsString(body);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofMillis(webhookTimeoutMs))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("Rule action WEBHOOK_POST success, ruleId={}, eventId={}, status={}",
                        rule.getRuleId(), event.getEventId(), response.statusCode());
            } else {
                log.warn("Rule action WEBHOOK_POST failed, ruleId={}, eventId={}, status={}, body={}",
                        rule.getRuleId(), event.getEventId(), response.statusCode(), response.body());
            }
        } catch (Exception e) {
            log.warn("Rule action WEBHOOK_POST error, ruleId={}, eventId={}", rule.getRuleId(), event.getEventId(), e);
        }
    }

    private String extractUrl(String actionPayload) {
        String payload = actionPayload.trim();
        if (payload.startsWith("{")) {
            try {
                Map<?, ?> map = objectMapper.readValue(payload, Map.class);
                Object url = map.get("url");
                return url == null ? null : String.valueOf(url);
            } catch (Exception e) {
                return null;
            }
        }
        return payload;
    }
}

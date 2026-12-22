package com.aiot.rule.notify;

import com.aiot.rule.security.WebhookUrlValidator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 企业微信群机器人通知通道（真实外发通道之一）。
 * Implements [AC-Notify]：打通短信/企业微信/邮件中的企业微信通道。
 * 复用 {@link WebhookUrlValidator} 做 SSRF 防护，HttpClient 禁用重定向，超时可配置。
 */
@Slf4j
@Component
public class WeComRobotNotificationChannel implements NotificationChannel {

    public static final String TYPE = "WECOM";

    private final ObjectMapper objectMapper;
    private final WebhookUrlValidator webhookUrlValidator;
    private final String webhookUrl;
    private final long timeoutMs;
    // 禁用自动重定向，防止 SSRF 经 3xx 跳转绕过校验
    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    public WeComRobotNotificationChannel(ObjectMapper objectMapper,
                                         WebhookUrlValidator webhookUrlValidator,
                                         @Value("${aiot.rule.action.notify.wecom.webhook-url:}") String webhookUrl,
                                         @Value("${aiot.rule.action.notify.timeout-ms:3000}") long timeoutMs) {
        this.objectMapper = objectMapper;
        this.webhookUrlValidator = webhookUrlValidator;
        this.webhookUrl = webhookUrl;
        this.timeoutMs = timeoutMs;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public boolean enabled() {
        return StringUtils.hasText(webhookUrl);
    }

    @Override
    public NotificationResult send(NotificationMessage message) {
        if (!enabled()) {
            return NotificationResult.failure(TYPE, 1, "企业微信通道未配置 webhook-url");
        }
        try {
            webhookUrlValidator.validate(webhookUrl);
        } catch (IllegalArgumentException e) {
            return NotificationResult.failure(TYPE, 1, "webhook-url 未通过 SSRF 校验: " + e.getMessage());
        }
        try {
            String requestBody = objectMapper.writeValueAsString(buildBody(message));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(webhookUrl))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300 && isWeComSuccess(response.body())) {
                return NotificationResult.success(TYPE, 1);
            }
            return NotificationResult.failure(TYPE, 1,
                    "企业微信返回失败, status=" + response.statusCode() + ", body=" + response.body());
        } catch (Exception e) {
            return NotificationResult.failure(TYPE, 1, "企业微信发送异常: " + e.getMessage());
        }
    }

    private Map<String, Object> buildBody(NotificationMessage message) {
        String content = buildContent(message);
        Map<String, Object> markdown = new LinkedHashMap<>();
        markdown.put("content", content);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("msgtype", "markdown");
        body.put("markdown", markdown);
        return body;
    }

    private String buildContent(NotificationMessage message) {
        StringBuilder sb = new StringBuilder();
        if (StringUtils.hasText(message.getTitle())) {
            sb.append(message.getTitle()).append('\n');
        }
        sb.append(message.getContent() == null ? "" : message.getContent());
        if (StringUtils.hasText(message.getDeviceId())) {
            sb.append("\n> 设备: ").append(message.getDeviceId());
        }
        if (StringUtils.hasText(message.getEventId())) {
            sb.append("\n> 事件: ").append(message.getEventId());
        }
        return sb.toString();
    }

    private boolean isWeComSuccess(String responseBody) {
        if (!StringUtils.hasText(responseBody)) {
            return false;
        }
        try {
            JsonNode node = objectMapper.readTree(responseBody);
            JsonNode errcode = node.get("errcode");
            return errcode != null && errcode.asInt(-1) == 0;
        } catch (Exception e) {
            log.warn("企业微信响应解析失败, body={}", responseBody);
            return false;
        }
    }
}

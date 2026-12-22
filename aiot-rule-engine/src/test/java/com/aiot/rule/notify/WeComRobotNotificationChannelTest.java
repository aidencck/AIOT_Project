package com.aiot.rule.notify;

import com.aiot.rule.security.WebhookUrlValidator;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Implements [AC-Notify]：验证企业微信通道的启用判定与 SSRF 防护（不发起真实网络请求）。
 */
class WeComRobotNotificationChannelTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final WebhookUrlValidator validator = new WebhookUrlValidator();

    @Test
    void shouldBeDisabledWhenWebhookUrlBlank() {
        WeComRobotNotificationChannel channel =
                new WeComRobotNotificationChannel(objectMapper, validator, "", 3000);

        assertThat(channel.type()).isEqualTo("WECOM");
        assertThat(channel.enabled()).isFalse();

        NotificationResult result = channel.send(NotificationMessage.builder().content("x").build());
        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorMessage()).contains("未配置 webhook-url");
    }

    @Test
    void shouldBeEnabledWhenWebhookUrlConfigured() {
        WeComRobotNotificationChannel channel =
                new WeComRobotNotificationChannel(objectMapper, validator, "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=x", 3000);

        assertThat(channel.enabled()).isTrue();
    }

    @Test
    void shouldRejectLoopbackWebhookUrlBySsrfGuard() {
        WeComRobotNotificationChannel channel =
                new WeComRobotNotificationChannel(objectMapper, validator, "http://127.0.0.1:8080/hook", 3000);

        NotificationResult result = channel.send(NotificationMessage.builder().content("x").build());

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getErrorMessage()).contains("SSRF 校验");
    }
}

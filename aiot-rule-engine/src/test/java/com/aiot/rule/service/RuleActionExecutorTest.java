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
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RuleActionExecutorTest {

    private ObjectMapper objectMapper;
    private OpsClosureService opsClosureService;
    private AiDiagnosisService aiDiagnosisService;
    private NotificationDispatchService notificationDispatchService;
    private RuleActionExecutor ruleActionExecutor;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        opsClosureService = mock(OpsClosureService.class);
        aiDiagnosisService = mock(AiDiagnosisService.class);
        notificationDispatchService = mock(NotificationDispatchService.class);
        Executor synchronousExecutor = Runnable::run;
        // WebhookUrlValidator 为 mock：validate 默认 doNothing，不会发起真实校验
        WebhookUrlValidator webhookUrlValidator = mock(WebhookUrlValidator.class);
        ruleActionExecutor = new RuleActionExecutor(objectMapper, opsClosureService, aiDiagnosisService,
                synchronousExecutor, webhookUrlValidator, notificationDispatchService);
    }

    @Test
    void shouldDefaultEmptyActionTypeToAlertLogAndInvokeClosure() {
        RuleDefinition rule = rule("", "default-payload");
        DeviceEvent event = event(DeviceEventType.DEVICE_OFFLINE);

        ruleActionExecutor.execute(rule, event);

        verify(opsClosureService).createAlarmAndWorkOrder(rule, event, "default-payload");
    }

    @Test
    void shouldNormalizeLowercaseAlarmCreateAndInvokeClosure() {
        RuleDefinition rule = rule("alarm_create", "payload");
        DeviceEvent event = event(DeviceEventType.DEVICE_OFFLINE);

        ruleActionExecutor.execute(rule, event);

        verify(opsClosureService).createAlarmAndWorkOrder(rule, event, "payload");
    }

    @Test
    void shouldInvokeClosureForExplicitAlertLogAction() {
        RuleDefinition rule = rule("ALERT_LOG", "payload");
        DeviceEvent event = event(DeviceEventType.DEVICE_OFFLINE);

        ruleActionExecutor.execute(rule, event);

        verify(opsClosureService).createAlarmAndWorkOrder(rule, event, "payload");
    }

    @Test
    void shouldMapDeviceOfflineToOfflineFlapAndDiagnose() {
        RuleDefinition rule = rule("AI_DIAGNOSE", null);
        DeviceEvent event = event(DeviceEventType.DEVICE_OFFLINE);

        ruleActionExecutor.execute(rule, event);

        ArgumentCaptor<AiDiagnosisRequest> captor = ArgumentCaptor.forClass(AiDiagnosisRequest.class);
        verify(aiDiagnosisService).diagnose(captor.capture());
        assertThat(captor.getValue().getDeviceId()).isEqualTo("device-1");
        assertThat(captor.getValue().getEventId()).isEqualTo("event-1");
        assertThat(captor.getValue().getSceneType()).isEqualTo("OFFLINE_FLAP");
    }

    @Test
    void shouldMapShadowDesiredUpdatedToShadowDiff() {
        RuleDefinition rule = rule("AI_DIAGNOSE", null);
        DeviceEvent event = event(DeviceEventType.SHADOW_DESIRED_UPDATED);

        ruleActionExecutor.execute(rule, event);

        ArgumentCaptor<AiDiagnosisRequest> captor = ArgumentCaptor.forClass(AiDiagnosisRequest.class);
        verify(aiDiagnosisService).diagnose(captor.capture());
        assertThat(captor.getValue().getSceneType()).isEqualTo("SHADOW_DIFF");
    }

    @Test
    void shouldMapShadowReportedUpdatedToShadowDiff() {
        RuleDefinition rule = rule("AI_DIAGNOSE", null);
        DeviceEvent event = event(DeviceEventType.SHADOW_REPORTED_UPDATED);

        ruleActionExecutor.execute(rule, event);

        ArgumentCaptor<AiDiagnosisRequest> captor = ArgumentCaptor.forClass(AiDiagnosisRequest.class);
        verify(aiDiagnosisService).diagnose(captor.capture());
        assertThat(captor.getValue().getSceneType()).isEqualTo("SHADOW_DIFF");
    }

    @Test
    void shouldMapProvisionFailedToProvisionFailure() {
        RuleDefinition rule = rule("AI_DIAGNOSE", null);
        DeviceEvent event = event(DeviceEventType.DEVICE_PROVISION_FAILED);

        ruleActionExecutor.execute(rule, event);

        ArgumentCaptor<AiDiagnosisRequest> captor = ArgumentCaptor.forClass(AiDiagnosisRequest.class);
        verify(aiDiagnosisService).diagnose(captor.capture());
        assertThat(captor.getValue().getSceneType()).isEqualTo("PROVISION_FAILURE");
    }

    @Test
    void shouldMapProvisionRejectedToProvisionFailure() {
        RuleDefinition rule = rule("AI_DIAGNOSE", null);
        DeviceEvent event = event(DeviceEventType.DEVICE_PROVISION_REJECTED);

        ruleActionExecutor.execute(rule, event);

        ArgumentCaptor<AiDiagnosisRequest> captor = ArgumentCaptor.forClass(AiDiagnosisRequest.class);
        verify(aiDiagnosisService).diagnose(captor.capture());
        assertThat(captor.getValue().getSceneType()).isEqualTo("PROVISION_FAILURE");
    }

    @Test
    void shouldSkipDiagnosisForUnsupportedEventType() {
        RuleDefinition rule = rule("AI_DIAGNOSE", null);
        DeviceEvent event = event(DeviceEventType.DEVICE_ONLINE);

        ruleActionExecutor.execute(rule, event);

        verify(aiDiagnosisService, never()).diagnose(any(AiDiagnosisRequest.class));
    }

    @Test
    void shouldSkipWebhookWhenPayloadEmpty() {
        RuleDefinition rule = rule("WEBHOOK_POST", "");
        DeviceEvent event = event(DeviceEventType.DEVICE_OFFLINE);

        ruleActionExecutor.execute(rule, event);

        verify(opsClosureService, never()).createAlarmAndWorkOrder(any(), any(), any());
        verify(aiDiagnosisService, never()).diagnose(any(AiDiagnosisRequest.class));
    }

    @Test
    void shouldSkipWebhookWhenPayloadHasInvalidUrl() {
        RuleDefinition rule = rule("WEBHOOK_POST", "{\"noUrl\":\"x\"}");
        DeviceEvent event = event(DeviceEventType.DEVICE_OFFLINE);

        ruleActionExecutor.execute(rule, event);

        verify(opsClosureService, never()).createAlarmAndWorkOrder(any(), any(), any());
        verify(aiDiagnosisService, never()).diagnose(any(AiDiagnosisRequest.class));
    }

    @Test
    void shouldDispatchNotifyActionWithParsedPayload() {
        when(notificationDispatchService.dispatch(any(NotificationMessage.class)))
                .thenReturn(NotificationResult.success("WECOM", 1));
        RuleDefinition rule = rule("NOTIFY", "{\"channel\":\"WECOM\",\"title\":\"设备离线\",\"content\":\"设备 d1 掉线\"}");
        DeviceEvent event = event(DeviceEventType.DEVICE_OFFLINE);

        ruleActionExecutor.execute(rule, event);

        ArgumentCaptor<NotificationMessage> captor = ArgumentCaptor.forClass(NotificationMessage.class);
        verify(notificationDispatchService).dispatch(captor.capture());
        NotificationMessage message = captor.getValue();
        assertThat(message.getChannel()).isEqualTo("WECOM");
        assertThat(message.getTitle()).isEqualTo("设备离线");
        assertThat(message.getContent()).isEqualTo("设备 d1 掉线");
        assertThat(message.getRuleId()).isEqualTo("rule-1");
        assertThat(message.getEventId()).isEqualTo("event-1");
        // NOTIFY 动作不进入告警-工单闭环
        verify(opsClosureService, never()).createAlarmAndWorkOrder(any(), any(), any());
    }

    @Test
    void shouldNormalizeLowercaseNotifyAndUseFallbackContentWhenPayloadBlank() {
        when(notificationDispatchService.dispatch(any(NotificationMessage.class)))
                .thenReturn(NotificationResult.success("WECOM", 1));
        RuleDefinition rule = rule("notify", null);
        DeviceEvent event = event(DeviceEventType.DEVICE_OFFLINE);

        ruleActionExecutor.execute(rule, event);

        ArgumentCaptor<NotificationMessage> captor = ArgumentCaptor.forClass(NotificationMessage.class);
        verify(notificationDispatchService).dispatch(captor.capture());
        NotificationMessage message = captor.getValue();
        assertThat(message.getChannel()).isNull();
        assertThat(message.getContent()).contains("ruleId=rule-1").contains("deviceId=device-1");
    }

    @Test
    void shouldNotFailRuleExecutionWhenNotifyDispatchReportsFailure() {
        when(notificationDispatchService.dispatch(any(NotificationMessage.class)))
                .thenReturn(NotificationResult.failure("WECOM", 3, "boom"));
        RuleDefinition rule = rule("NOTIFY", "content-text");
        DeviceEvent event = event(DeviceEventType.DEVICE_OFFLINE);

        ruleActionExecutor.execute(rule, event);

        verify(notificationDispatchService).dispatch(any(NotificationMessage.class));
        verify(opsClosureService, never()).createAlarmAndWorkOrder(any(), any(), any());
    }

    @Test
    void shouldLogErrorWithStructuredFieldsWhenNotifyDispatchFails() {
        when(notificationDispatchService.dispatch(any(NotificationMessage.class)))
                .thenReturn(NotificationResult.failure("WECOM", 3, "boom"));
        RuleDefinition rule = rule("NOTIFY", "content-text");
        DeviceEvent event = event(DeviceEventType.DEVICE_OFFLINE);

        Logger logger = (Logger) LoggerFactory.getLogger(RuleActionExecutor.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            ruleActionExecutor.execute(rule, event);
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).anySatisfy(logEvent -> {
            assertThat(logEvent.getLevel()).isEqualTo(Level.ERROR);
            assertThat(logEvent.getFormattedMessage())
                    .contains("reason=SEND_FAILED", "ruleId=rule-1", "eventId=event-1",
                            "channel=WECOM", "attempts=3", "error=boom");
        });
    }

    private RuleDefinition rule(String actionType, String actionPayload) {
        return RuleDefinition.builder()
                .ruleId("rule-1")
                .conditionEventType("DEVICE_OFFLINE")
                .conditionDeviceId("device-1")
                .actionType(actionType)
                .actionPayload(actionPayload)
                .status("APPROVED")
                .build();
    }

    private DeviceEvent event(DeviceEventType eventType) {
        return DeviceEvent.builder()
                .eventId("event-1")
                .eventType(eventType)
                .deviceId("device-1")
                .timestamp(123456789L)
                .build();
    }
}

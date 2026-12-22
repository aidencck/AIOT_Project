package com.aiot.rule.notify;

import com.aiot.rule.model.AuditRecord;
import com.aiot.rule.repository.OpsRecordRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;

/**
 * Implements [AC-Notify]：验证通知中心的可追踪（审计）与失败可重试语义。
 */
class NotificationDispatchServiceTest {

    private NotificationDispatchService newService(NotificationChannel channel, OpsRecordRepository repository,
                                                   int maxAttempts) {
        NotificationDispatchService service = new NotificationDispatchService(List.of(channel), repository);
        ReflectionTestUtils.setField(service, "defaultChannel", "FAKE");
        ReflectionTestUtils.setField(service, "maxAttempts", maxAttempts);
        ReflectionTestUtils.setField(service, "retryBackoffMs", 0L);
        return service;
    }

    @Test
    void shouldSucceedOnFirstAttemptAndAuditSent() {
        OpsRecordRepository repository = mock(OpsRecordRepository.class);
        FakeChannel channel = new FakeChannel(0);
        NotificationDispatchService service = newService(channel, repository, 3);

        NotificationResult result = service.dispatch(
                NotificationMessage.builder().ruleId("rule-1").eventId("event-1").deviceId("dev-1").build());

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getAttempts()).isEqualTo(1);
        assertThat(channel.calls).isEqualTo(1);
        ArgumentCaptor<AuditRecord> captor = ArgumentCaptor.forClass(AuditRecord.class);
        verify(repository).saveAudit(captor.capture());
        AuditRecord audit = captor.getValue();
        assertThat(audit.getEventType()).isEqualTo("NOTIFICATION_SENT");
        assertThat(audit.getOperator()).isEqualTo("system");
        assertThat(audit.getTargetId()).isEqualTo("rule-1");
        assertThat(audit.getDetails()).contains("channel=FAKE", "attempts=1", "eventId=event-1", "deviceId=dev-1");
    }

    @Test
    void shouldRetryUntilSuccessAndAuditSentWithFinalAttemptCount() {
        OpsRecordRepository repository = mock(OpsRecordRepository.class);
        FakeChannel channel = new FakeChannel(2);
        NotificationDispatchService service = newService(channel, repository, 3);

        NotificationResult result = service.dispatch(NotificationMessage.builder().ruleId("rule-1").build());

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getAttempts()).isEqualTo(3);
        assertThat(channel.calls).isEqualTo(3);
        ArgumentCaptor<AuditRecord> captor = ArgumentCaptor.forClass(AuditRecord.class);
        verify(repository).saveAudit(captor.capture());
        assertThat(captor.getValue().getEventType()).isEqualTo("NOTIFICATION_SENT");
    }

    @Test
    void shouldAuditFailureAfterExhaustingAllAttempts() {
        OpsRecordRepository repository = mock(OpsRecordRepository.class);
        FakeChannel channel = new FakeChannel(Integer.MAX_VALUE);
        NotificationDispatchService service = newService(channel, repository, 3);

        NotificationResult result = service.dispatch(NotificationMessage.builder().ruleId("rule-1").build());

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getAttempts()).isEqualTo(3);
        assertThat(result.getErrorMessage()).isEqualTo("fail#3");
        assertThat(channel.calls).isEqualTo(3);
        ArgumentCaptor<AuditRecord> captor = ArgumentCaptor.forClass(AuditRecord.class);
        verify(repository).saveAudit(captor.capture());
        AuditRecord audit = captor.getValue();
        assertThat(audit.getEventType()).isEqualTo("NOTIFICATION_FAILED");
        assertThat(audit.getDetails()).contains("attempts=3", "error=fail#3");
    }

    @Test
    void shouldReportUnknownChannelWithoutInvokingChannel() {
        OpsRecordRepository repository = mock(OpsRecordRepository.class);
        FakeChannel channel = new FakeChannel(0);
        NotificationDispatchService service = newService(channel, repository, 3);

        NotificationResult result = service.dispatch(
                NotificationMessage.builder().channel("SMS").ruleId("rule-1").build());

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getChannel()).isEqualTo("SMS");
        assertThat(result.getErrorMessage()).contains("未知通知通道");
        assertThat(channel.calls).isZero();
        verify(repository).saveAudit(org.mockito.ArgumentMatchers.any(AuditRecord.class));
    }

    @Test
    void shouldReportDisabledChannelWithoutRetry() {
        OpsRecordRepository repository = mock(OpsRecordRepository.class);
        FakeChannel channel = new FakeChannel(0);
        channel.enabled = false;
        NotificationDispatchService service = newService(channel, repository, 3);

        NotificationResult result = service.dispatch(NotificationMessage.builder().ruleId("rule-1").build());

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getAttempts()).isZero();
        assertThat(result.getErrorMessage()).contains("未启用");
        assertThat(channel.calls).isZero();
        verify(repository, times(1)).saveAudit(org.mockito.ArgumentMatchers.any(AuditRecord.class));
    }

    private static final class FakeChannel implements NotificationChannel {
        private final int failures;
        private int calls;
        private boolean enabled = true;

        private FakeChannel(int failures) {
            this.failures = failures;
        }

        @Override
        public String type() {
            return "FAKE";
        }

        @Override
        public boolean enabled() {
            return enabled;
        }

        @Override
        public NotificationResult send(NotificationMessage message) {
            calls++;
            if (calls <= failures) {
                return NotificationResult.failure("FAKE", 1, "fail#" + calls);
            }
            return NotificationResult.success("FAKE", 1);
        }
    }
}

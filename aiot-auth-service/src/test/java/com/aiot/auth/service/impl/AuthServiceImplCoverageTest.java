package com.aiot.auth.service.impl;

import com.aiot.auth.dto.EmqxAuthReq;
import com.aiot.auth.dto.EmqxWebhookReq;
import com.aiot.auth.entity.DeviceCredential;
import com.aiot.auth.repository.DeviceCredentialRepository;
import com.aiot.auth.service.AuthMetrics;
import com.aiot.common.config.RedisUtils;
import com.aiot.common.security.DeviceSecretCodec;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.TimeUnit;

import static com.aiot.auth.utils.SignUtils.signWithHmacSha256;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link AuthServiceImpl} 分支覆盖测试：聚焦 CI 基线未覆盖的拒绝/异常/边界分支
 * （吊销拦截、签名不一致、Webhook 签名缺失/偏离/重放、状态同步分支、发布重试与死信兜底、
 * 凭证读穿缓存命中/未命中/负缓存、缓存刷新与吊销的入参校验）。
 * 全部依赖以 Mockito mock，禁止真实网络/DB/Redis。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceImplCoverageTest {

    private static final String MAIN_STREAM = "aiot:stream:device-event";
    private static final String DLQ_STREAM = "aiot:stream:device-event:dlq";
    private static final String WEBHOOK_SECRET = "webhook-secret-1";

    @Mock
    private DeviceCredentialRepository credentialRepository;

    @Mock
    private RedisUtils redisUtils;

    @Mock
    private AuthMetrics authMetrics;

    @InjectMocks
    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "deviceSecretCodec", new DeviceSecretCodec(""));
        ReflectionTestUtils.setField(authService, "objectMapper", new ObjectMapper());
        ReflectionTestUtils.setField(authService, "webhookSecret", WEBHOOK_SECRET);
        ReflectionTestUtils.setField(authService, "webhookMaxSkewSeconds", 300L);
        ReflectionTestUtils.setField(authService, "internalToken", "inner-token-2026");
        ReflectionTestUtils.setField(authService, "deviceStatusStream", MAIN_STREAM);
        ReflectionTestUtils.setField(authService, "deviceStatusStreamDlq", DLQ_STREAM);
        ReflectionTestUtils.setField(authService, "publishMaxRetries", 2);
    }

    // ---------------- authenticateDevice ----------------

    @Test
    void authenticateDevice_whenDeviceRevoked_shouldDenyWithRevokedReason() {
        DeviceCredential credential = credential("dev-1", "gdev-1", "secret-1");
        stubIdentityLookupMissThenDbHit("u-1", credential, "gdev-1");
        when(redisUtils.buildGlobalKey("auth", "revoked", "gdev-1")).thenReturn("revoked-key");
        when(redisUtils.get("revoked-key")).thenReturn("1");

        EmqxAuthReq req = authReq("client-1", "u-1", "whatever");

        assertFalse(authService.authenticateDevice(req));
        verify(authMetrics).recordAuthDeny("revoked");
    }

    @Test
    void authenticateDevice_whenSignatureMismatch_shouldDenyWithMismatchReason() {
        DeviceCredential credential = credential("dev-1", "gdev-1", "secret-1");
        stubIdentityLookupMissThenDbHit("u-2", credential, "gdev-1");

        EmqxAuthReq req = authReq("client-1", "u-2", "wrong-password");

        assertFalse(authService.authenticateDevice(req));
        verify(authMetrics).recordAuthDeny("signature_mismatch");
    }

    @Test
    void authenticateDevice_whenGlobalDeviceIdBlank_shouldFallBackToDeviceIdAndAuthenticate() {
        // globalDeviceId 与 deviceId 均为空 -> 覆盖 resolveGlobalDeviceId 回退分支与写缓存空值短路分支
        DeviceCredential credential = credential(null, null, "secret-9");
        when(redisUtils.buildGlobalKey("auth", "credential-index", "u-9")).thenReturn("idx-9");
        when(redisUtils.get("idx-9")).thenReturn(null);
        when(credentialRepository.selectByIdentity("u-9")).thenReturn(credential);

        EmqxAuthReq req = authReq("client-9", "u-9", signWithHmacSha256("client-9", "secret-9"));

        assertTrue(authService.authenticateDevice(req));
    }

    @Test
    void authenticateDevice_whenIndexCacheHit_shouldAuthenticateWithoutDatabase() {
        DeviceCredential cached = credential("dev-3", "gdev-3", "secret-3");
        when(redisUtils.buildGlobalKey("auth", "credential-index", "u-3")).thenReturn("idx-3");
        when(redisUtils.get("idx-3")).thenReturn("gdev-3");
        when(redisUtils.buildGlobalKey("auth", "credential", "gdev-3")).thenReturn("cred-3");
        when(redisUtils.get("cred-3")).thenReturn(cached);

        EmqxAuthReq req = authReq("client-3", "u-3", signWithHmacSha256("client-3", "secret-3"));

        assertTrue(authService.authenticateDevice(req));
        verify(credentialRepository, never()).selectByIdentity(anyString());
    }

    @Test
    void authenticateDevice_whenIndexHoldsNegativeSentinel_shouldDenyWithoutDatabase() {
        when(redisUtils.buildGlobalKey("auth", "credential-index", "u-4")).thenReturn("idx-4");
        when(redisUtils.get("idx-4")).thenReturn("");

        EmqxAuthReq req = authReq("client-4", "u-4", "pwd");

        assertFalse(authService.authenticateDevice(req));
        verify(authMetrics).recordAuthDeny("credential_not_found");
        verify(credentialRepository, never()).selectByIdentity(anyString());
    }

    @Test
    void authenticateDevice_whenIndexHitButCacheMiss_shouldFallBackToDatabase() {
        DeviceCredential credential = credential("dev-5", "gdev-5", "secret-5");
        when(redisUtils.buildGlobalKey("auth", "credential-index", "u-5")).thenReturn("idx-5");
        when(redisUtils.get("idx-5")).thenReturn("gdev-5");
        when(redisUtils.buildGlobalKey("auth", "credential", "gdev-5")).thenReturn("cred-5");
        // 主缓存返回值非 DeviceCredential 类型 -> 视为未命中，回源数据库
        when(redisUtils.get("cred-5")).thenReturn("not-a-credential");
        when(credentialRepository.selectByIdentity("u-5")).thenReturn(credential);

        EmqxAuthReq req = authReq("client-5", "u-5", signWithHmacSha256("client-5", "secret-5"));

        assertTrue(authService.authenticateDevice(req));
        verify(credentialRepository).selectByIdentity("u-5");
    }

    @Test
    void authenticateDevice_whenIndexValueNotString_shouldFallBackToDatabase() {
        DeviceCredential credential = credential("dev-6", "gdev-6", "secret-6");
        when(redisUtils.buildGlobalKey("auth", "credential-index", "u-6")).thenReturn("idx-6");
        when(redisUtils.get("idx-6")).thenReturn(12345);
        when(credentialRepository.selectByIdentity("u-6")).thenReturn(credential);

        EmqxAuthReq req = authReq("client-6", "u-6", signWithHmacSha256("client-6", "secret-6"));

        assertTrue(authService.authenticateDevice(req));
    }

    @Test
    void authenticateDevice_whenIdentityBlank_shouldDeny() {
        EmqxAuthReq req = authReq("client-7", null, "pwd");

        assertFalse(authService.authenticateDevice(req));
        verify(authMetrics).recordAuthDeny("credential_not_found");
    }

    @Test
    void authenticateDevice_whenCredentialNotFound_shouldWriteNegativeCache() {
        when(redisUtils.buildGlobalKey("auth", "credential-index", "u-8")).thenReturn("idx-8");
        when(redisUtils.get("idx-8")).thenReturn(null);
        when(credentialRepository.selectByIdentity("u-8")).thenReturn(null);

        EmqxAuthReq req = authReq("client-8", "u-8", "pwd");

        assertFalse(authService.authenticateDevice(req));
        verify(redisUtils).set("idx-8", "", 60L, TimeUnit.SECONDS);
    }

    // ---------------- verifyWebhookSignature / verifyWebhook ----------------

    @Test
    void verifyWebhookSignature_whenSecretMissing_shouldReject() {
        ReflectionTestUtils.setField(authService, "webhookSecret", "");

        assertFalse(authService.verifyWebhookSignature("client.connected", "c1", "u1", 1L, "sig"));
        verify(authMetrics).recordWebhookReject("secret_missing");
    }

    @Test
    void verifyWebhookSignature_whenSignatureHeaderMissing_shouldReject() {
        assertFalse(authService.verifyWebhookSignature("client.connected", "c1", "u1", 1L, null));
        verify(authMetrics).recordWebhookReject("signature_missing");
    }

    @Test
    void verifyWebhookSignature_whenTimestampNull_shouldReject() {
        assertFalse(authService.verifyWebhookSignature("client.connected", "c1", "u1", null, "sig"));
        verify(authMetrics).recordWebhookReject("signature_missing");
    }

    @Test
    void verifyWebhookSignature_whenTimestampOutOfRange_shouldReject() {
        long staleTimestamp = System.currentTimeMillis() / 1000L - 1_000_000L;

        assertFalse(authService.verifyWebhookSignature("client.connected", "c1", "u1", staleTimestamp, "sig"));
        verify(authMetrics).recordWebhookReject("timestamp_skew");
    }

    @Test
    void verifyWebhookSignature_whenSignatureInvalid_shouldReject() {
        long now = System.currentTimeMillis() / 1000L;

        assertFalse(authService.verifyWebhookSignature("client.connected", "c1", "u1", now, "deadbeef"));
        verify(authMetrics).recordWebhookReject("signature_invalid");
    }

    @Test
    void verifyWebhookSignature_whenReplayDetected_shouldReject() {
        long now = System.currentTimeMillis() / 1000L;
        String signature = signWithHmacSha256(webhookPayload("client.connected", "c1", "u1", now), WEBHOOK_SECRET);
        when(redisUtils.setIfAbsent(startsWith("aiot:auth:webhook:replay:"), eq("1"), eq(300L), eq(TimeUnit.SECONDS)))
                .thenReturn(false);

        assertFalse(authService.verifyWebhookSignature("client.connected", "c1", "u1", now, signature));
        verify(authMetrics).recordWebhookReject("replay");
    }

    @Test
    void verifyWebhookSignature_whenValid_shouldPassAndRegisterReplayGuard() {
        long now = System.currentTimeMillis() / 1000L;
        String signature = signWithHmacSha256(webhookPayload("client.connected", "c1", "u1", now), WEBHOOK_SECRET);
        when(redisUtils.setIfAbsent(anyString(), eq("1"), eq(300L), eq(TimeUnit.SECONDS))).thenReturn(true);

        assertTrue(authService.verifyWebhookSignature("client.connected", "c1", "u1", now, signature));
    }

    @Test
    void verifyWebhookSignature_whenOptionalFieldsNull_shouldBuildPayloadAndPass() {
        long now = System.currentTimeMillis() / 1000L;
        String signature = signWithHmacSha256(webhookPayload(null, null, null, now), WEBHOOK_SECRET);
        when(redisUtils.setIfAbsent(anyString(), eq("1"), eq(300L), eq(TimeUnit.SECONDS))).thenReturn(true);

        assertTrue(authService.verifyWebhookSignature(null, null, null, now, signature));
    }

    @Test
    void verifyWebhook_whenInternalTokenNotConfigured_shouldFallBackToSignature() {
        ReflectionTestUtils.setField(authService, "internalToken", "");
        ReflectionTestUtils.setField(authService, "webhookSecret", "");

        assertFalse(authService.verifyWebhook("client.connected", "c1", "u1", 1L, "sig", "tok"));
        verify(authMetrics).recordWebhookReject("secret_missing");
    }

    // ---------------- handleDeviceStatusWebhook ----------------

    @Test
    void handleDeviceStatusWebhook_whenCredentialMissing_shouldIgnore() {
        EmqxWebhookReq req = webhookReq("client.connected", "sn-x", 1_786_000_000L);
        when(redisUtils.buildGlobalKey("auth", "credential-index", "sn-x")).thenReturn("idx-x");
        when(redisUtils.get("idx-x")).thenReturn(null);
        when(credentialRepository.selectByIdentity("sn-x")).thenReturn(null);

        authService.handleDeviceStatusWebhook(req);

        verify(redisUtils, never()).addToStream(anyString(), any());
    }

    @Test
    void handleDeviceStatusWebhook_whenDisconnected_shouldDeleteStatusAndPublishOffline() {
        DeviceCredential credential = credential("dev-d", "gdev-d", "secret-d");
        stubIdentityLookupMissThenDbHit("u-d", credential, "gdev-d");
        when(redisUtils.buildGlobalKey("device", "status", "gdev-d")).thenReturn("status-d");

        authService.handleDeviceStatusWebhook(webhookReq("client.disconnected", "u-d", 1_786_000_000L));

        verify(redisUtils).delete("status-d");
        verify(redisUtils).addToStream(eq(MAIN_STREAM), argThat(fields ->
                "gdev-d".equals(fields.get("deviceId")) && "DEVICE_OFFLINE".equals(fields.get("eventType"))));
    }

    @Test
    void handleDeviceStatusWebhook_whenActionUnknown_shouldNotTouchStatus() {
        DeviceCredential credential = credential("dev-u", "gdev-u", "secret-u");
        stubIdentityLookupMissThenDbHit("u-u", credential, "gdev-u");
        when(redisUtils.buildGlobalKey("device", "status", "gdev-u")).thenReturn("status-u");

        authService.handleDeviceStatusWebhook(webhookReq("client.unknown", "u-u", 1_786_000_000L));

        verify(redisUtils, never()).set(anyString(), any());
        verify(redisUtils, never()).delete(anyString());
        verify(redisUtils, never()).addToStream(anyString(), any());
    }

    @Test
    void handleDeviceStatusWebhook_whenTimestampNull_shouldUseCurrentTimeAndPublish() {
        DeviceCredential credential = credential("dev-n", "gdev-n", "secret-n");
        stubIdentityLookupMissThenDbHit("u-n", credential, "gdev-n");
        when(redisUtils.buildGlobalKey("device", "status", "gdev-n")).thenReturn("status-n");

        authService.handleDeviceStatusWebhook(webhookReq("client.connected", "u-n", null));

        verify(redisUtils).set("status-n", "online", 120L, TimeUnit.SECONDS);
        verify(redisUtils).addToStream(eq(MAIN_STREAM), argThat(fields ->
                "gdev-n".equals(fields.get("deviceId")) && "DEVICE_ONLINE".equals(fields.get("eventType"))));
    }

    @Test
    void handleDeviceStatusWebhook_whenPublishRetriesThenSucceeds_shouldNotWriteDlq() {
        DeviceCredential credential = credential("dev-r", "gdev-r", "secret-r");
        stubIdentityLookupMissThenDbHit("u-r", credential, "gdev-r");
        when(redisUtils.buildGlobalKey("device", "status", "gdev-r")).thenReturn("status-r");
        when(redisUtils.addToStream(eq(MAIN_STREAM), any()))
                .thenThrow(new RuntimeException("redis down"))
                .thenThrow(new RuntimeException("redis down"))
                .thenReturn(null);

        authService.handleDeviceStatusWebhook(webhookReq("client.connected", "u-r", 1_786_000_000L));

        verify(redisUtils, times(3)).addToStream(eq(MAIN_STREAM), any());
        verify(redisUtils, never()).addToStream(eq(DLQ_STREAM), any());
    }

    @Test
    void handleDeviceStatusWebhook_whenAllRetriesFail_shouldWriteDlq() {
        DeviceCredential credential = credential("dev-dlq", "gdev-dlq", "secret-dlq");
        stubIdentityLookupMissThenDbHit("u-dlq", credential, "gdev-dlq");
        when(redisUtils.buildGlobalKey("device", "status", "gdev-dlq")).thenReturn("status-dlq");
        when(redisUtils.addToStream(eq(MAIN_STREAM), any())).thenThrow(new RuntimeException("redis down"));

        authService.handleDeviceStatusWebhook(webhookReq("client.connected", "u-dlq", 1_786_000_000L));

        verify(redisUtils, times(3)).addToStream(eq(MAIN_STREAM), any());
        verify(redisUtils).addToStream(eq(DLQ_STREAM), argThat(fields -> "RuntimeException".equals(fields.get("reason"))));
    }

    @Test
    void handleDeviceStatusWebhook_whenDlqAlsoFails_shouldSwallowException() {
        DeviceCredential credential = credential("dev-x2", "gdev-x2", "secret-x2");
        stubIdentityLookupMissThenDbHit("u-x2", credential, "gdev-x2");
        when(redisUtils.buildGlobalKey("device", "status", "gdev-x2")).thenReturn("status-x2");
        when(redisUtils.addToStream(anyString(), any())).thenThrow(new RuntimeException("redis down"));

        authService.handleDeviceStatusWebhook(webhookReq("client.connected", "u-x2", 1_786_000_000L));

        verify(redisUtils, times(3)).addToStream(eq(MAIN_STREAM), any());
        verify(redisUtils).addToStream(eq(DLQ_STREAM), any());
    }

    @Test
    void handleDeviceStatusWebhook_whenSerializationFails_shouldSkipPublish() throws Exception {
        ObjectMapper failingMapper = mock(ObjectMapper.class);
        when(failingMapper.writeValueAsString(any())).thenThrow(mock(JsonProcessingException.class));
        ReflectionTestUtils.setField(authService, "objectMapper", failingMapper);

        DeviceCredential credential = credential("dev-s", "gdev-s", "secret-s");
        stubIdentityLookupMissThenDbHit("u-s", credential, "gdev-s");
        when(redisUtils.buildGlobalKey("device", "status", "gdev-s")).thenReturn("status-s");

        authService.handleDeviceStatusWebhook(webhookReq("client.connected", "u-s", 1_786_000_000L));

        verify(redisUtils, never()).addToStream(anyString(), any());
    }

    // ---------------- refreshDeviceAuthCache ----------------

    @Test
    void refreshDeviceAuthCache_whenDeviceIdBlank_shouldThrow() {
        assertThrows(IllegalArgumentException.class, () -> authService.refreshDeviceAuthCache("   "));
    }

    @Test
    void refreshDeviceAuthCache_whenDeviceNotFound_shouldReturnFalse() {
        when(credentialRepository.selectByIdentity("dev-missing")).thenReturn(null);

        assertFalse(authService.refreshDeviceAuthCache("dev-missing"));
    }

    @Test
    void refreshDeviceAuthCache_whenFound_shouldDeleteAuthCache() {
        when(credentialRepository.selectByIdentity("dev-f")).thenReturn(credential("dev-f", "gdev-f", "secret-f"));
        when(redisUtils.buildGlobalKey("auth", "credential", "gdev-f")).thenReturn("auth-cred-f");

        assertTrue(authService.refreshDeviceAuthCache("dev-f"));
        verify(redisUtils).delete("auth-cred-f");
    }

    // ---------------- revokeDeviceAccess ----------------

    @Test
    void revokeDeviceAccess_whenClientIdBlank_shouldThrow() {
        assertThrows(IllegalArgumentException.class, () -> authService.revokeDeviceAccess("", "reason"));
    }

    @Test
    void revokeDeviceAccess_whenDeviceNotFound_shouldReturnFalse() {
        when(credentialRepository.selectByIdentity("c-missing")).thenReturn(null);

        assertFalse(authService.revokeDeviceAccess("c-missing", "reason"));
    }

    @Test
    void revokeDeviceAccess_whenReasonBlank_shouldUseDefaultMarker() {
        when(credentialRepository.selectByIdentity("c-r")).thenReturn(credential("dev-rv", "gdev-rv", "secret-rv"));
        when(redisUtils.buildGlobalKey("device", "status", "gdev-rv")).thenReturn("status-rv");
        when(redisUtils.buildGlobalKey("auth", "revoked", "gdev-rv")).thenReturn("revoked-rv");

        assertTrue(authService.revokeDeviceAccess("c-r", "  "));
        verify(redisUtils).delete("status-rv");
        verify(redisUtils).set("revoked-rv", "revoked");
    }

    @Test
    void revokeDeviceAccess_whenReasonProvided_shouldStoreReason() {
        when(credentialRepository.selectByIdentity("c-r2")).thenReturn(credential("dev-rv2", "gdev-rv2", "secret-rv2"));
        when(redisUtils.buildGlobalKey("device", "status", "gdev-rv2")).thenReturn("status-rv2");
        when(redisUtils.buildGlobalKey("auth", "revoked", "gdev-rv2")).thenReturn("revoked-rv2");

        assertTrue(authService.revokeDeviceAccess("c-r2", "compromised"));
        verify(redisUtils).delete("status-rv2");
        verify(redisUtils).set("revoked-rv2", "compromised");
    }

    // ---------------- helpers ----------------

    private void stubIdentityLookupMissThenDbHit(String identity, DeviceCredential credential, String globalDeviceId) {
        when(redisUtils.buildGlobalKey("auth", "credential-index", identity)).thenReturn("idx:" + identity);
        when(redisUtils.get("idx:" + identity)).thenReturn(null);
        when(credentialRepository.selectByIdentity(identity)).thenReturn(credential);
        when(redisUtils.buildGlobalKey("auth", "credential", globalDeviceId)).thenReturn("cred:" + globalDeviceId);
    }

    private static String webhookPayload(String action, String clientId, String username, long timestamp) {
        return String.format("%s.%s.%s.%d",
                action == null ? "" : action,
                clientId == null ? "" : clientId,
                username == null ? "" : username,
                timestamp);
    }

    private static DeviceCredential credential(String deviceId, String globalDeviceId, String secret) {
        DeviceCredential credential = new DeviceCredential();
        credential.setDeviceId(deviceId);
        credential.setGlobalDeviceId(globalDeviceId);
        credential.setDeviceSecret(secret);
        credential.setAuthIdentity("auth-" + deviceId);
        credential.setDeviceSn("sn-" + deviceId);
        return credential;
    }

    private static EmqxAuthReq authReq(String clientid, String username, String password) {
        EmqxAuthReq req = new EmqxAuthReq();
        req.setClientid(clientid);
        req.setUsername(username);
        req.setPassword(password);
        return req;
    }

    private static EmqxWebhookReq webhookReq(String action, String username, Long timestamp) {
        EmqxWebhookReq req = new EmqxWebhookReq();
        req.setAction(action);
        req.setUsername(username);
        req.setTimestamp(timestamp);
        return req;
    }
}

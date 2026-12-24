package com.aiot.home.client;

import com.aiot.common.api.Result;
import com.aiot.common.api.ResultCode;
import com.aiot.common.dto.tenant.TenantProvisionResp;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.http.CrossServiceHttpExecutor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 租户开通客户端测试：成功返回租户；缺少令牌/地址、响应异常（null/失败码/空数据/空租户）等快速失败分支。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TenantProvisionClientTest {

    @Mock
    private CrossServiceHttpExecutor crossServiceHttpExecutor;

    @Mock
    private WebClient.Builder webClientBuilder;

    private TenantProvisionClient client;

    @BeforeEach
    void setUp() {
        client = new TenantProvisionClient(crossServiceHttpExecutor, webClientBuilder);
        ReflectionTestUtils.setField(client, "deviceServiceBaseUrl", "http://device-service");
        ReflectionTestUtils.setField(client, "internalToken", "internal-token");
    }

    private static Result<TenantProvisionResp> resultWith(String tenantId) {
        TenantProvisionResp resp = new TenantProvisionResp();
        resp.setTenantId(tenantId);
        return Result.success(resp);
    }

    @Test
    void provision_returnsTenantId() {
        when(crossServiceHttpExecutor.execute(anyString(), any())).thenReturn(resultWith("t-1"));

        assertEquals("t-1", client.provision("u-1", "alice", null));
    }

    @Test
    void provision_failFastWhenTokenMissing() {
        ReflectionTestUtils.setField(client, "internalToken", "");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> client.provision("u-1", "alice", null));
        assertEquals(ResultCode.FAILED, ex.getResultCode());
        verifyNoInteractions(crossServiceHttpExecutor);
    }

    @Test
    void provision_failFastWhenBaseUrlMissing() {
        ReflectionTestUtils.setField(client, "deviceServiceBaseUrl", "");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> client.provision("u-1", "alice", null));
        assertEquals(ResultCode.FAILED, ex.getResultCode());
        verifyNoInteractions(crossServiceHttpExecutor);
    }

    @Test
    void provision_failFastWhenResultNull() {
        when(crossServiceHttpExecutor.execute(anyString(), any())).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> client.provision("u-1", "alice", null));
        assertEquals(ResultCode.FAILED, ex.getResultCode());
    }

    @Test
    void provision_failFastWhenResultCodeFailed() {
        when(crossServiceHttpExecutor.execute(anyString(), any())).thenReturn(Result.fail("boom"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> client.provision("u-1", "alice", null));
        assertEquals(ResultCode.FAILED, ex.getResultCode());
    }

    @Test
    void provision_failFastWhenDataNull() {
        when(crossServiceHttpExecutor.execute(anyString(), any())).thenReturn(Result.success(null));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> client.provision("u-1", "alice", null));
        assertEquals(ResultCode.FAILED, ex.getResultCode());
    }

    @Test
    void provision_failFastWhenTenantIdBlank() {
        when(crossServiceHttpExecutor.execute(anyString(), any())).thenReturn(resultWith(" "));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> client.provision("u-1", "alice", null));
        assertEquals(ResultCode.FAILED, ex.getResultCode());
    }
}

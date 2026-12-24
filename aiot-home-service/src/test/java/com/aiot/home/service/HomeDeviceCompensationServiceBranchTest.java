package com.aiot.home.service;

import com.aiot.common.api.Result;
import com.aiot.common.api.ResultCode;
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
 * HomeDeviceCompensationService 分支：缺少令牌/地址/目标、响应异常（null/失败码/数据非真）、执行期异常。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class HomeDeviceCompensationServiceBranchTest {

    @Mock
    private CrossServiceHttpExecutor crossServiceHttpExecutor;

    @Mock
    private WebClient.Builder webClientBuilder;

    private HomeDeviceCompensationService service;

    @BeforeEach
    void setUp() {
        service = new HomeDeviceCompensationService(crossServiceHttpExecutor, webClientBuilder);
        ReflectionTestUtils.setField(service, "deviceServiceBaseUrl", "http://device-service");
        ReflectionTestUtils.setField(service, "internalToken", "internal-token");
    }

    @Test
    void failFastWhenBaseUrlMissing() {
        ReflectionTestUtils.setField(service, "deviceServiceBaseUrl", "");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.unbindDevicesByHomeId("home-1"));
        assertEquals(ResultCode.FAILED, ex.getResultCode());
        verifyNoInteractions(crossServiceHttpExecutor);
    }

    @Test
    void failFastWhenTargetBlank() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.unbindDevicesByHomeId("  "));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
        verifyNoInteractions(crossServiceHttpExecutor);
    }

    @Test
    void successWhenResultTrue() {
        when(crossServiceHttpExecutor.execute(anyString(), any())).thenReturn(Result.success(Boolean.TRUE));

        service.unbindDevicesByRoomId("room-1");
    }

    @Test
    void failWhenResultNull() {
        when(crossServiceHttpExecutor.execute(anyString(), any())).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.unbindDevicesByHomeId("home-1"));
        assertEquals(ResultCode.FAILED, ex.getResultCode());
    }

    @Test
    void failWhenResultCodeFailed() {
        when(crossServiceHttpExecutor.execute(anyString(), any())).thenReturn(Result.fail("boom"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.unbindDevicesByHomeId("home-1"));
        assertEquals(ResultCode.FAILED, ex.getResultCode());
    }

    @Test
    void failWhenResultDataNotTrue() {
        when(crossServiceHttpExecutor.execute(anyString(), any())).thenReturn(Result.success(Boolean.FALSE));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.unbindDevicesByHomeId("home-1"));
        assertEquals(ResultCode.FAILED, ex.getResultCode());
    }

    @Test
    void failWhenExecutorThrows() {
        when(crossServiceHttpExecutor.execute(anyString(), any()))
                .thenThrow(new RuntimeException("network"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.unbindDevicesByHomeId("home-1"));
        assertEquals(ResultCode.FAILED, ex.getResultCode());
    }
}

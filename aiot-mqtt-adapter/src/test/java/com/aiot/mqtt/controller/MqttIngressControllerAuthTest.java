package com.aiot.mqtt.controller;

import com.aiot.common.exception.GlobalExceptionHandler;
import com.aiot.mqtt.config.AuthInterceptor;
import com.aiot.mqtt.dto.MqttDispatchResponse;
import com.aiot.mqtt.service.MqttIngressService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MQTT 内部入站端点越权否证测试。
 * Implements [AC-5]：/api/v1/mqtt/** 由统一拦截器保护，
 * 缺 token / 错误 token → 401 且不放行到业务；正确 token → 放行。
 */
class MqttIngressControllerAuthTest {

    private static final String VALID_TOKEN = "internal-secret-token-0123456789";
    private static final String WRONG_TOKEN = "internal-wrong-token-9876543210";
    private static final String BODY =
            "{\"messageId\":\"m1\",\"deviceId\":\"d1\",\"topic\":\"t/1\",\"payload\":\"{}\"}";

    private MqttIngressService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(MqttIngressService.class);
        when(service.dispatchToParser(any())).thenReturn(new MqttDispatchResponse());

        AuthInterceptor authInterceptor = new AuthInterceptor();
        ReflectionTestUtils.setField(authInterceptor, "internalToken", VALID_TOKEN);

        mockMvc = MockMvcBuilders.standaloneSetup(new MqttIngressController(service))
                .addInterceptors(authInterceptor)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void shouldRejectWhenInternalTokenMissing() throws Exception {
        mockMvc.perform(post("/api/v1/mqtt/messages")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isUnauthorized());

        verify(service, never()).dispatchToParser(any());
    }

    @Test
    void shouldRejectWhenInternalTokenWrong() throws Exception {
        mockMvc.perform(post("/api/v1/mqtt/messages")
                        .header("X-Internal-Token", WRONG_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isUnauthorized());

        verify(service, never()).dispatchToParser(any());
    }

    @Test
    void shouldAllowWhenInternalTokenValid() throws Exception {
        mockMvc.perform(post("/api/v1/mqtt/messages")
                        .header("X-Internal-Token", VALID_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isOk());

        verify(service).dispatchToParser(any());
    }
}

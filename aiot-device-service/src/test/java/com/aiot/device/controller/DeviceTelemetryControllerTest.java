package com.aiot.device.controller;

import com.aiot.common.config.GlobalResponseHandler;
import com.aiot.common.config.ResponseContractResolver;
import com.aiot.common.exception.GlobalExceptionHandler;
import com.aiot.device.dto.DeviceTelemetryResp;
import com.aiot.device.service.DeviceTelemetryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DeviceTelemetryControllerTest {

    private MockMvc mockMvc;
    private DeviceTelemetryService deviceTelemetryService;

    @BeforeEach
    void setUp() {
        deviceTelemetryService = mock(DeviceTelemetryService.class);
        DeviceTelemetryController controller = new DeviceTelemetryController();
        ReflectionTestUtils.setField(controller, "deviceTelemetryService", deviceTelemetryService);

        ObjectMapper objectMapper = new ObjectMapper();
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler(),
                        new GlobalResponseHandler(objectMapper, new ResponseContractResolver()))
                .build();
    }

    @Test
    void query_shouldReturnWrappedTelemetryList() throws Exception {
        DeviceTelemetryResp resp = new DeviceTelemetryResp();
        resp.setEventId("evt-1");
        resp.setDeviceId("gdev-1");
        resp.setProperties(Map.of("temp", 26.5));
        when(deviceTelemetryService.query(eq("dev-1"), any(), any(), any())).thenReturn(List.of(resp));

        mockMvc.perform(get("/api/v1/devices/dev-1/telemetry"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].eventId").value("evt-1"))
                .andExpect(jsonPath("$.data[0].deviceId").value("gdev-1"))
                .andExpect(jsonPath("$.data[0].properties.temp").value(26.5));
    }

    @Test
    void query_shouldParseFromAndToIsoDateTime() throws Exception {
        when(deviceTelemetryService.query(eq("dev-1"), any(), any(), any())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/devices/dev-1/telemetry")
                        .param("from", "2025-01-01T00:00:00")
                        .param("to", "2025-01-02T00:00:00")
                        .param("limit", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        ArgumentCaptor<LocalDateTime> fromCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> toCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<Integer> limitCaptor = ArgumentCaptor.forClass(Integer.class);
        verify(deviceTelemetryService)
                .query(eq("dev-1"), fromCaptor.capture(), toCaptor.capture(), limitCaptor.capture());
        assertEquals(LocalDateTime.of(2025, 1, 1, 0, 0), fromCaptor.getValue());
        assertEquals(LocalDateTime.of(2025, 1, 2, 0, 0), toCaptor.getValue());
        assertEquals(100, limitCaptor.getValue());
    }
}

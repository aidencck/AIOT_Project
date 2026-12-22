package com.aiot.device.controller;

import com.aiot.common.config.GlobalResponseHandler;
import com.aiot.common.config.ResponseContractResolver;
import com.aiot.common.exception.GlobalExceptionHandler;
import com.aiot.device.dto.CommandResp;
import com.aiot.device.dto.DeviceCommandResp;
import com.aiot.device.service.DeviceCommandService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DeviceCommandControllerTest {

    private MockMvc mockMvc;
    private DeviceCommandService deviceCommandService;

    @BeforeEach
    void setUp() {
        deviceCommandService = mock(DeviceCommandService.class);
        DeviceCommandController controller = new DeviceCommandController();
        ReflectionTestUtils.setField(controller, "deviceCommandService", deviceCommandService);

        ObjectMapper objectMapper = new ObjectMapper();
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler(),
                        new GlobalResponseHandler(objectMapper, new ResponseContractResolver()))
                .build();
    }

    @Test
    void submitCommand_shouldReturnWrappedCommandResp() throws Exception {
        CommandResp resp = new CommandResp();
        resp.setCommandId("cid-1");
        resp.setStatus("SENT");
        when(deviceCommandService.submitCommand(eq("dev-1"), any())).thenReturn(resp);

        mockMvc.perform(post("/api/v1/devices/dev-1/commands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "commandName": "switch",
                                  "params": {"power": 1}
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.commandId").value("cid-1"))
                .andExpect(jsonPath("$.data.status").value("SENT"));
    }

    @Test
    void submitCommand_shouldRejectBlankCommandName() throws Exception {
        mockMvc.perform(post("/api/v1/devices/dev-1/commands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "params": {"power": 1}
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        verify(deviceCommandService, never()).submitCommand(any(), any());
    }

    @Test
    void getCommand_shouldReturnWrappedDeviceCommandResp() throws Exception {
        DeviceCommandResp resp = new DeviceCommandResp();
        resp.setCommandId("cid-1");
        resp.setDeviceId("gdev-1");
        resp.setStatus("ACKED");
        when(deviceCommandService.getCommand("dev-1", "cid-1")).thenReturn(resp);

        mockMvc.perform(get("/api/v1/devices/dev-1/commands/cid-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.commandId").value("cid-1"))
                .andExpect(jsonPath("$.data.status").value("ACKED"));
    }
}

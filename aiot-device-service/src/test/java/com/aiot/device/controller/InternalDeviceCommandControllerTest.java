package com.aiot.device.controller;

import com.aiot.common.api.Result;
import com.aiot.device.dto.CommandDispatchedReq;
import com.aiot.device.service.DeviceCommandService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InternalDeviceCommandControllerTest {

    @Test
    void markDispatched_shouldReturnWrappedResult() {
        DeviceCommandService deviceCommandService = mock(DeviceCommandService.class);
        when(deviceCommandService.markDispatched("cid-1", "mid-1")).thenReturn(true);
        InternalDeviceCommandController controller = new InternalDeviceCommandController();
        ReflectionTestUtils.setField(controller, "deviceCommandService", deviceCommandService);

        CommandDispatchedReq req = new CommandDispatchedReq();
        req.setMessageId("mid-1");

        Result<Boolean> result = controller.markDispatched("cid-1", req);

        assertEquals(200, result.getCode());
        assertTrue(result.getData());
        verify(deviceCommandService).markDispatched("cid-1", "mid-1");
    }
}

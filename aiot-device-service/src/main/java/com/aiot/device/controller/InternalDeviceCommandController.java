package com.aiot.device.controller;

import com.aiot.common.api.Result;
import com.aiot.device.dto.CommandDispatchedReq;
import com.aiot.device.service.DeviceCommandService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * MQTT 下行桥接回填入口（内部调用）。
 *
 * <p>Implements [T1]：aiot-mqtt-adapter 将 COMMAND_DISPATCH 下行到 EMQX 成功后，
 * 携带 {@code X-Internal-Token} 回调本接口回填 {@code device_command.message_id}。</p>
 *
 * <p>鉴权统一由 {@code GatewayHeaderAuthInterceptor} 对 {@code /api/v1/internal/**}
 * 路径校验 X-Internal-Token，无需控制器内重复校验。</p>
 */
@Hidden
@RestController
@RequestMapping("/api/v1/internal/devices/commands")
@Validated
public class InternalDeviceCommandController {

    @Autowired
    private DeviceCommandService deviceCommandService;

    @PostMapping("/{commandId}/dispatched")
    public Result<Boolean> markDispatched(@PathVariable @NotBlank(message = "commandId 不能为空") String commandId,
                                          @RequestBody @Valid CommandDispatchedReq req) {
        boolean updated = deviceCommandService.markDispatched(commandId, req.getMessageId());
        return Result.success(updated);
    }
}

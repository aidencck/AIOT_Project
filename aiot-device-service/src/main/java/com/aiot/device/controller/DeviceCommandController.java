package com.aiot.device.controller;

import com.aiot.device.annotation.RequireHomePermission;
import com.aiot.device.annotation.ResourceType;
import com.aiot.device.dto.CommandReq;
import com.aiot.device.dto.CommandResp;
import com.aiot.device.dto.DeviceCommandResp;
import com.aiot.device.service.DeviceCommandService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import com.aiot.common.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Implements [D1/W2.2] 设备指令下发闭环接口。
 */
@Tag(name = "设备指令", description = "设备指令下发与状态查询接口")
@RestController
@RequestMapping("/api/v1/devices/{deviceId}/commands")
@Validated
@SecurityRequirement(name = OpenApiConfig.SECURITY_SCHEME_NAME)
public class DeviceCommandController {

    @Autowired
    private DeviceCommandService deviceCommandService;

    @Operation(summary = "下发设备指令", description = "向指定设备下发控制指令，返回指令 ID 与状态")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "400", description = "参数校验失败")
    @ApiResponse(responseCode = "404", description = "设备不存在")
    @PostMapping
    @RequireHomePermission(minRole = 2, denyMessage = "无权限下发设备指令", resourceType = ResourceType.DEVICE, resourceIdParam = "deviceId")
    public CommandResp submitCommand(@Parameter(description = "设备 ID") @PathVariable @NotBlank(message = "deviceId 不能为空") String deviceId,
                                     @Valid @RequestBody CommandReq req) {
        return deviceCommandService.submitCommand(deviceId, req);
    }

    @Operation(summary = "查询设备指令", description = "查询指定设备下的指令详情与状态")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "404", description = "设备或指令不存在")
    @GetMapping("/{commandId}")
    @RequireHomePermission(minRole = 3, denyMessage = "无权限查看设备指令", resourceType = ResourceType.DEVICE, resourceIdParam = "deviceId")
    public DeviceCommandResp getCommand(@Parameter(description = "设备 ID") @PathVariable @NotBlank(message = "deviceId 不能为空") String deviceId,
                                        @Parameter(description = "指令 ID") @PathVariable @NotBlank(message = "commandId 不能为空") String commandId) {
        return deviceCommandService.getCommand(deviceId, commandId);
    }
}

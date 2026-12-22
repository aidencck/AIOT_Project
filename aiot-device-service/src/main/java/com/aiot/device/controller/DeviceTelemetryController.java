package com.aiot.device.controller;

import com.aiot.device.annotation.RequireHomePermission;
import com.aiot.device.annotation.ResourceType;
import com.aiot.device.dto.DeviceTelemetryResp;
import com.aiot.device.service.DeviceTelemetryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import com.aiot.common.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Implements [D5/W2.3] 设备遥测（物模型属性上报）查询接口。
 */
@Tag(name = "设备遥测", description = "设备物模型属性遥测查询接口")
@RestController
@RequestMapping("/api/v1/devices/{deviceId}/telemetry")
@Validated
@SecurityRequirement(name = OpenApiConfig.SECURITY_SCHEME_NAME)
public class DeviceTelemetryController {

    @Autowired
    private DeviceTelemetryService deviceTelemetryService;

    @Operation(summary = "查询设备遥测", description = "按设备与时间范围（倒序）查询物模型属性上报记录")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "404", description = "设备不存在")
    @GetMapping
    @RequireHomePermission(minRole = 3, denyMessage = "无权限查看设备遥测", resourceType = ResourceType.DEVICE, resourceIdParam = "deviceId")
    public List<DeviceTelemetryResp> query(
            @Parameter(description = "设备 ID") @PathVariable @NotBlank(message = "deviceId 不能为空") String deviceId,
            @Parameter(description = "起始时间（ISO-8601 date-time，含）")
            @RequestParam(value = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @Parameter(description = "结束时间（ISO-8601 date-time，含）")
            @RequestParam(value = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @Parameter(description = "返回条数上限，默认 50，最大 500")
            @RequestParam(value = "limit", required = false) Integer limit) {
        return deviceTelemetryService.query(deviceId, from, to, limit);
    }
}

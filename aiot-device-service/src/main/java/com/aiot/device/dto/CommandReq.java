package com.aiot.device.dto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class CommandReq {
    @Schema(description = "命令名称")
    @NotBlank(message = "commandName 不能为空")
    private String commandName;
    @Schema(description = "命令参数")
    private Object params;
    @Schema(description = "链路追踪 ID（可选）")
    private String traceId;
}

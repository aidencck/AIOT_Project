package com.aiot.device.dto;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CommandResp {
    @Schema(description = "指令 ID")
    private String commandId;
    @Schema(description = "消息 ID")
    private String messageId;
    @Schema(description = "命令状态")
    private String status;
}

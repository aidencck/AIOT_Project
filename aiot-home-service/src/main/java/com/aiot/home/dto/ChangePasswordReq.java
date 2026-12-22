package com.aiot.home.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ChangePasswordReq {

    @Schema(description = "原密码", example = "oldPass123")
    @NotBlank(message = "oldPassword 不能为空")
    private String oldPassword;

    @Schema(description = "新密码", example = "newPass123")
    @NotBlank(message = "newPassword 不能为空")
    @Size(min = 6, max = 64, message = "newPassword 长度需在6-64之间")
    private String newPassword;
}

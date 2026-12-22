package com.aiot.home.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UserUpdateReq {

    @Schema(description = "昵称（可选）", example = "张三")
    @Size(max = 32, message = "nickname 长度不能超过32")
    private String nickname;

    @Schema(description = "手机号（可选）", example = "13800138000")
    @Pattern(regexp = "^1\\d{10}$", message = "phone 格式不正确")
    private String phone;
}

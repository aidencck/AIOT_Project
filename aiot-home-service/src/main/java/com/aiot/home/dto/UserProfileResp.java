package com.aiot.home.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 当前登录用户资料响应（不含密码等敏感字段）
 */
@Data
public class UserProfileResp {

    @Schema(description = "用户ID", example = "user_001")
    private String userId;

    @Schema(description = "全局用户ID", example = "global_user_001")
    private String globalUserId;

    @Schema(description = "手机号", example = "13800138000")
    private String phone;

    @Schema(description = "昵称", example = "张三")
    private String nickname;
}

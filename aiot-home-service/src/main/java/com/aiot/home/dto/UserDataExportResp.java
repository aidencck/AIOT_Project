package com.aiot.home.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 数据主体可携带导出响应（DSAR 访问/可携带）。
 *
 * <p>Implements [P0-D]：出海合规——数据可携带（GDPR Art.15 访问 / Art.20 可携带、PIPL 第45条）。
 * 仅含非敏感 PII：凭据字段（密码等）一律不导出，手机号脱敏（138****8000）。</p>
 */
@Data
public class UserDataExportResp {

    @Schema(description = "用户ID", example = "user_001")
    private String userId;

    @Schema(description = "全局用户ID", example = "global_user_001")
    private String globalUserId;

    @Schema(description = "脱敏手机号", example = "138****8000")
    private String phoneMasked;

    @Schema(description = "昵称", example = "张三")
    private String nickname;

    @Schema(description = "数据驻留区域（GDPR/PIPL 数据本地化标识）", example = "cn")
    private String region;

    @Schema(description = "账号创建时间")
    private LocalDateTime createTime;

    @Schema(description = "导出时间")
    private LocalDateTime exportedAt;
}

package com.aiot.home.controller;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.home.dto.ChangePasswordReq;
import com.aiot.home.dto.LoginReq;
import com.aiot.home.dto.LoginResp;
import com.aiot.home.dto.RegisterReq;
import com.aiot.home.dto.UserUpdateReq;
import com.aiot.home.dto.UserProfileResp;
import com.aiot.home.dto.UserDataExportResp;
import com.aiot.home.service.UserService;
import com.aiot.home.utils.UserContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.aiot.common.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * 用户接口
 */
@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "用户接口", description = "用户注册、登录与个人资料相关接口")
@SecurityRequirement(name = OpenApiConfig.SECURITY_SCHEME_NAME)
public class UserController {

    @Autowired
    private UserService userService;

    @Operation(summary = "用户注册", description = "注册新用户", security = {})
    @ApiResponse(responseCode = "201", description = "创建成功")
    @ApiResponse(responseCode = "400", description = "参数校验失败")
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Void register(@Valid @RequestBody RegisterReq req) {
        userService.register(req);
        return null;
    }

    @Operation(summary = "用户登录", description = "用户登录并获取访问令牌", security = {})
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "400", description = "参数校验失败")
    @PostMapping("/login")
    public LoginResp login(@Valid @RequestBody LoginReq req) {
        return userService.login(req);
    }

    @Operation(summary = "查询当前用户信息", description = "查询当前登录用户资料（不含密码）")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "401", description = "未登录")
    @GetMapping("/me")
    public UserProfileResp getCurrentUser() {
        return userService.getProfile(currentUserId());
    }

    @Operation(summary = "修改当前用户密码", description = "校验原密码后修改密码")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "400", description = "原密码错误或参数校验失败")
    @ApiResponse(responseCode = "401", description = "未登录")
    @PutMapping("/me/password")
    public Void changePassword(@Valid @RequestBody ChangePasswordReq req) {
        userService.changePassword(currentUserId(), req);
        return null;
    }

    @Operation(summary = "更新当前用户资料", description = "更新当前登录用户昵称/手机号（手机号需唯一）")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "400", description = "参数校验失败或手机号已被注册")
    @ApiResponse(responseCode = "401", description = "未登录")
    @PutMapping("/me")
    public Void updateProfile(@Valid @RequestBody UserUpdateReq req) {
        userService.updateProfile(currentUserId(), req);
        return null;
    }

    @Operation(summary = "注销当前用户", description = "注销当前登录用户（软删除，保留审计）")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "401", description = "未登录")
    @DeleteMapping("/me")
    public Void deactivate() {
        userService.deactivate(currentUserId());
        return null;
    }

    // Implements [P0-D] DSAR 删除闭环：数据主体删除请求（GDPR Art.17 / PIPL 第47条）
    @Operation(summary = "数据主体删除请求（DSAR）",
            description = "注销并匿名化当前用户的 PII（不可逆），标记逻辑删除并保留审计留痕；仅允许操作本人数据，越权返回 403")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "401", description = "未登录")
    @ApiResponse(responseCode = "403", description = "越权：非本人数据")
    @DeleteMapping("/{userId}/dsar")
    public Void dsarDelete(@PathVariable("userId") String userId) {
        userService.dsarDelete(userId, currentUserId());
        return null;
    }

    // Implements [P0-D] 数据可携带导出（GDPR Art.15 访问 / Art.20 可携带、PIPL 第45条）
    @Operation(summary = "数据可携带导出",
            description = "导出当前用户 PII 结构化视图（手机号脱敏、不含密码等凭据）；仅允许导出本人数据，越权返回 403")
    @ApiResponse(responseCode = "200", description = "成功")
    @ApiResponse(responseCode = "401", description = "未登录")
    @ApiResponse(responseCode = "403", description = "越权：非本人数据")
    @GetMapping("/{userId}/export")
    public UserDataExportResp export(@PathVariable("userId") String userId) {
        return userService.exportUserData(userId, currentUserId());
    }

    /**
     * 从网关透传 / JWT 解析出的身份上下文中获取当前登录用户ID，未登录直接拒绝。
     */
    private String currentUserId() {
        UserContext.UserInfo userInfo = UserContext.get();
        if (userInfo == null || userInfo.getUserId() == null || userInfo.getUserId().isBlank()) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "用户未登录");
        }
        return userInfo.getUserId();
    }
}

package com.aiot.home.controller;

import com.aiot.common.api.ResultCode;
import com.aiot.common.config.GlobalResponseHandler;
import com.aiot.common.config.ResponseContractResolver;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.exception.GlobalExceptionHandler;
import com.aiot.home.dto.UserProfileResp;
import com.aiot.home.service.UserService;
import com.aiot.home.utils.UserContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 用户个人中心（/me）接口测试：覆盖成功 / 失败 / 越权（未登录）/ 边界。
 */
class UserControllerMeIntegrationTest {

    private MockMvc mockMvc;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = mock(UserService.class);
        UserController userController = new UserController();
        ReflectionTestUtils.setField(userController, "userService", userService);

        ObjectMapper objectMapper = new ObjectMapper();
        mockMvc = MockMvcBuilders.standaloneSetup(userController)
                .setControllerAdvice(new GlobalExceptionHandler(),
                        new GlobalResponseHandler(objectMapper, new ResponseContractResolver()))
                .build();
    }

    @AfterEach
    void tearDown() {
        UserContext.remove();
    }

    private void loginAs(String userId) {
        UserContext.set(new UserContext.UserInfo(userId, userId, "13800138000"));
    }

    @Test
    void getCurrentUser_shouldReturnProfileWhenLoggedIn() throws Exception {
        loginAs("u-1");
        UserProfileResp resp = new UserProfileResp();
        resp.setUserId("u-1");
        resp.setGlobalUserId("u-1");
        resp.setPhone("13800138000");
        resp.setNickname("alice");
        when(userService.getProfile("u-1")).thenReturn(resp);

        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.userId").value("u-1"))
                .andExpect(jsonPath("$.data.nickname").value("alice"));
    }

    @Test
    void getCurrentUser_shouldRejectWhenNotLoggedIn() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void changePassword_shouldReturnOkOnSuccess() throws Exception {
        loginAs("u-1");
        doNothing().when(userService).changePassword(anyString(), any());

        mockMvc.perform(put("/api/v1/users/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"oldPassword":"oldPass123","newPassword":"newPass456"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void changePassword_shouldReturnBadRequestWhenOldPasswordWrong() throws Exception {
        loginAs("u-1");
        doThrow(new BusinessException(ResultCode.VALIDATE_FAILED, "原密码错误"))
                .when(userService).changePassword(anyString(), any());

        mockMvc.perform(put("/api/v1/users/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"oldPassword":"wrongPass","newPassword":"newPass456"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void updateProfile_shouldReturnBadRequestWhenPhoneDuplicated() throws Exception {
        loginAs("u-1");
        doThrow(new BusinessException(ResultCode.VALIDATE_FAILED, "手机号已被注册"))
                .when(userService).updateProfile(anyString(), any());

        mockMvc.perform(put("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phone":"13900139000"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void updateProfile_shouldReturnOkOnSuccess() throws Exception {
        loginAs("u-1");
        doNothing().when(userService).updateProfile(anyString(), any());

        mockMvc.perform(put("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"bob","phone":"13900139000"}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void deactivate_shouldReturnOkOnSuccess() throws Exception {
        loginAs("u-1");
        doNothing().when(userService).deactivate(anyString());

        mockMvc.perform(delete("/api/v1/users/me"))
                .andExpect(status().isOk());
    }

    @Test
    void updateProfile_shouldRejectWhenNotLoggedIn() throws Exception {
        mockMvc.perform(put("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nickname":"bob"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }
}

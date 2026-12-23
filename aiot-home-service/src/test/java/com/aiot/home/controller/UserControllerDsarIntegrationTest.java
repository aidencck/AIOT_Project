package com.aiot.home.controller;

import com.aiot.common.api.ResultCode;
import com.aiot.common.config.GlobalResponseHandler;
import com.aiot.common.config.ResponseContractResolver;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.exception.GlobalExceptionHandler;
import com.aiot.home.dto.UserDataExportResp;
import com.aiot.home.service.UserService;
import com.aiot.home.utils.UserContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Implements [P0-D] DSAR 删除 / 数据可携带导出接口测试：覆盖成功 / 未授权 / 越权 / 边界。
 */
class UserControllerDsarIntegrationTest {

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
    void dsarDelete_shouldReturnOkOnSuccess() throws Exception {
        loginAs("u-1");
        doNothing().when(userService).dsarDelete(anyString(), anyString());

        mockMvc.perform(delete("/api/v1/users/u-1/dsar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }

    @Test
    void dsarDelete_shouldRejectWhenNotLoggedIn() throws Exception {
        mockMvc.perform(delete("/api/v1/users/u-1/dsar"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void dsarDelete_shouldReturnForbiddenWhenNotSelf() throws Exception {
        loginAs("u-1");
        doThrow(new BusinessException(ResultCode.FORBIDDEN, "无权操作该用户数据"))
                .when(userService).dsarDelete(eq("u-2"), anyString());

        mockMvc.perform(delete("/api/v1/users/u-2/dsar"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void dsarDelete_shouldReturnBadRequestWhenUserNotFound() throws Exception {
        loginAs("u-1");
        doThrow(new BusinessException(ResultCode.VALIDATE_FAILED, "用户不存在"))
                .when(userService).dsarDelete(anyString(), anyString());

        mockMvc.perform(delete("/api/v1/users/u-1/dsar"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void export_shouldReturnMaskedPiiOnSuccess() throws Exception {
        loginAs("u-1");
        UserDataExportResp resp = new UserDataExportResp();
        resp.setUserId("u-1");
        resp.setGlobalUserId("u-1");
        resp.setPhoneMasked("138****8000");
        resp.setNickname("alice");
        resp.setRegion("cn");
        when(userService.exportUserData("u-1", "u-1")).thenReturn(resp);

        mockMvc.perform(get("/api/v1/users/u-1/export"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.phoneMasked").value("138****8000"))
                .andExpect(jsonPath("$.data.region").value("cn"));
    }

    @Test
    void export_shouldRejectWhenNotLoggedIn() throws Exception {
        mockMvc.perform(get("/api/v1/users/u-1/export"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void export_shouldReturnForbiddenWhenNotSelf() throws Exception {
        loginAs("u-1");
        doThrow(new BusinessException(ResultCode.FORBIDDEN, "无权操作该用户数据"))
                .when(userService).exportUserData(eq("u-2"), anyString());

        mockMvc.perform(get("/api/v1/users/u-2/export"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));
    }

    @Test
    void export_shouldReturnBadRequestWhenUserNotFound() throws Exception {
        loginAs("u-1");
        when(userService.exportUserData(anyString(), anyString()))
                .thenThrow(new BusinessException(ResultCode.VALIDATE_FAILED, "用户不存在"));

        mockMvc.perform(get("/api/v1/users/u-1/export"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }
}

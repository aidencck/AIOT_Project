package com.aiot.home.service.impl;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.common.security.jwt.AiotJwtService;
import com.aiot.home.client.TenantProvisionClient;
import com.aiot.home.dto.ChangePasswordReq;
import com.aiot.home.dto.LoginReq;
import com.aiot.home.dto.UserDataExportResp;
import com.aiot.home.dto.UserProfileResp;
import com.aiot.home.dto.UserUpdateReq;
import com.aiot.home.entity.User;
import com.aiot.home.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * UserServiceImpl 补充分支：空密码、MD5 不匹配、globalUserId 回落、手机号脱敏边界、资料更新的空值分支、DSAR 影响行数为 0。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserServiceImplBranchTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private AiotJwtService jwtService;

    @Mock
    private TenantProvisionClient tenantProvisionClient;

    @InjectMocks
    private UserServiceImpl userService;

    private static LoginReq loginReq() {
        LoginReq req = new LoginReq();
        req.setPhone("13800138000");
        req.setPassword("123456");
        return req;
    }

    @Test
    void login_whenStoredPasswordNull_throws() {
        User user = new User();
        user.setId("u-1");
        user.setPhone("13800138000");
        user.setPassword(null);
        when(userRepository.selectOne(any())).thenReturn(user);

        BusinessException ex = assertThrows(BusinessException.class, () -> userService.login(loginReq()));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
    }

    @Test
    void login_whenMd5PasswordMismatch_throws() {
        User user = new User();
        user.setId("u-1");
        user.setPhone("13800138000");
        user.setPassword(DigestUtils.md5DigestAsHex("other".getBytes(StandardCharsets.UTF_8)));
        when(userRepository.selectOne(any())).thenReturn(user);

        assertThrows(BusinessException.class, () -> userService.login(loginReq()));
        verify(userRepository, never()).updateById(any(User.class));
    }

    @Test
    void getProfile_whenGlobalUserIdMissing_fallsBackToId() {
        User user = new User();
        user.setId("u-1");
        user.setGlobalUserId("  ");
        user.setPhone("13800138000");
        when(userRepository.selectById("u-1")).thenReturn(user);

        UserProfileResp resp = userService.getProfile("u-1");

        assertEquals("u-1", resp.getGlobalUserId());
    }

    @Test
    void changePassword_whenStoredPasswordNull_fails() {
        User user = new User();
        user.setId("u-1");
        user.setPassword(null);
        when(userRepository.selectById("u-1")).thenReturn(user);

        ChangePasswordReq req = new ChangePasswordReq();
        req.setOldPassword("oldPass123");
        req.setNewPassword("newPass456");

        BusinessException ex = assertThrows(BusinessException.class, () -> userService.changePassword("u-1", req));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
    }

    @Test
    void updateProfile_whenPhoneUnchangedAndNicknameBlank_keepsFields() {
        User user = new User();
        user.setId("u-1");
        user.setPhone("13800138000");
        user.setNickname("alice");
        when(userRepository.selectById("u-1")).thenReturn(user);

        UserUpdateReq req = new UserUpdateReq();
        req.setPhone("13800138000");
        req.setNickname("  ");

        userService.updateProfile("u-1", req);

        verify(userRepository, never()).selectCount(any());
        verify(userRepository).updateById(user);
        assertEquals("alice", user.getNickname());
    }

    @Test
    void updateProfile_whenPhoneBlank_skipsUniquenessCheck() {
        User user = new User();
        user.setId("u-1");
        user.setPhone("13800138000");
        when(userRepository.selectById("u-1")).thenReturn(user);

        UserUpdateReq req = new UserUpdateReq();
        req.setPhone("   ");
        req.setNickname("bob");

        userService.updateProfile("u-1", req);

        verify(userRepository, never()).selectCount(any());
        assertEquals("bob", user.getNickname());
    }

    @Test
    void dsarDelete_whenAnonymizeAffectsZero_throws() {
        User user = new User();
        user.setId("u-1");
        user.setPhone("13800138000");
        when(userRepository.selectById("u-1")).thenReturn(user);
        when(userRepository.anonymizeUser(anyString(), anyString(), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(0);

        BusinessException ex = assertThrows(BusinessException.class, () -> userService.dsarDelete("u-1", "u-1"));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
    }

    @Test
    void dsarDelete_whenOperatorBlank_rejected() {
        BusinessException ex = assertThrows(BusinessException.class, () -> userService.dsarDelete("u-1", "  "));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
        verify(userRepository, never()).selectById(anyString());
    }

    @Test
    void exportUserData_whenPhoneShort_masksFully() {
        User user = new User();
        user.setId("u-1");
        user.setPhone("12345");
        user.setNickname("alice");
        when(userRepository.selectById("u-1")).thenReturn(user);

        UserDataExportResp resp = userService.exportUserData("u-1", "u-1");

        assertEquals("*****", resp.getPhoneMasked());
    }

    @Test
    void exportUserData_whenPhoneNull_returnsNullMask() {
        User user = new User();
        user.setId("u-1");
        user.setPhone(null);
        user.setNickname("alice");
        when(userRepository.selectById("u-1")).thenReturn(user);

        UserDataExportResp resp = userService.exportUserData("u-1", "u-1");

        assertNull(resp.getPhoneMasked());
    }

    @Test
    void exportUserData_whenOperatorNull_rejected() {
        BusinessException ex = assertThrows(BusinessException.class, () -> userService.exportUserData("u-1", null));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void register_whenTenantProvisionReturnsTenant_idWritten() {
        com.aiot.home.dto.RegisterReq req = new com.aiot.home.dto.RegisterReq();
        req.setPhone("13800138000");
        req.setPassword("123456");
        req.setNickname("bob");
        when(userRepository.selectCount(any())).thenReturn(0L);
        when(tenantProvisionClient.provision(anyString(), eq("bob"), any())).thenReturn("t-1");

        userService.register(req);

        verify(userRepository).insertWithTenant(anyString(), eq("t-1"), anyString(),
                eq("13800138000"), anyString(), eq("bob"));
    }
}

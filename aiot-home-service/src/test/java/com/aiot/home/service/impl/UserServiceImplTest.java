package com.aiot.home.service.impl;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.home.dto.ChangePasswordReq;
import com.aiot.home.dto.LoginReq;
import com.aiot.home.dto.LoginResp;
import com.aiot.home.dto.RegisterReq;
import com.aiot.home.dto.UserUpdateReq;
import com.aiot.home.dto.UserProfileResp;
import com.aiot.home.entity.User;
import com.aiot.home.repository.UserRepository;
import com.aiot.home.client.TenantProvisionClient;
import com.aiot.common.security.jwt.AiotJwtService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private AiotJwtService jwtService;

    @Mock
    private TenantProvisionClient tenantProvisionClient;

    @InjectMocks
    private UserServiceImpl userService;

    @Test
    void login_shouldUpgradeMd5PasswordAndReturnToken() {
        LoginReq req = new LoginReq();
        req.setPhone("13800138000");
        req.setPassword("123456");

        User user = new User();
        user.setId("u-1");
        user.setGlobalUserId("gu-1");
        user.setPhone(req.getPhone());
        user.setNickname("alice");
        user.setPassword(DigestUtils.md5DigestAsHex(req.getPassword().getBytes(StandardCharsets.UTF_8)));

        when(userRepository.selectOne(any(LambdaQueryWrapper.class))).thenReturn(user);
        when(userRepository.selectTenantIdByPhone(req.getPhone())).thenReturn("tenant-acme");
        when(jwtService.issueUserToken("u-1", "gu-1", req.getPhone(), "tenant-acme")).thenReturn("mock-token");

        LoginResp resp = userService.login(req);

        assertEquals("mock-token", resp.getToken());
        assertEquals("u-1", resp.getUserId());
        assertEquals("gu-1", resp.getGlobalUserId());
        assertEquals("alice", resp.getNickname());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).updateById(captor.capture());
        assertNotNull(captor.getValue().getPassword());
        assertTrue(captor.getValue().getPassword().startsWith("$2"));
        // Implements [D4/W2.4]：登录签发的 token 必须携带用户所属租户
        verify(jwtService).issueUserToken("u-1", "gu-1", req.getPhone(), "tenant-acme");
    }

    @Test
    void login_shouldFallbackToDefaultTenantWhenTenantMissing() {
        LoginReq req = new LoginReq();
        req.setPhone("13800138000");
        req.setPassword("123456");

        User user = new User();
        user.setId("u-1");
        user.setGlobalUserId("gu-1");
        user.setPhone(req.getPhone());
        user.setPassword(DigestUtils.md5DigestAsHex(req.getPassword().getBytes(StandardCharsets.UTF_8)));

        when(userRepository.selectOne(any(LambdaQueryWrapper.class))).thenReturn(user);
        when(userRepository.selectTenantIdByPhone(req.getPhone())).thenReturn(null);
        when(jwtService.issueUserToken("u-1", "gu-1", req.getPhone(), "platform")).thenReturn("mock-token");

        LoginResp resp = userService.login(req);

        assertEquals("mock-token", resp.getToken());
        // Implements [D4/W2.4]：用户无租户记录时回落默认租户 platform（与 TenantContext.DEFAULT_TENANT 对齐）
        verify(jwtService).issueUserToken("u-1", "gu-1", req.getPhone(), "platform");
    }

    @Test
    void login_shouldThrowWhenPasswordIncorrect() {
        LoginReq req = new LoginReq();
        req.setPhone("13800138000");
        req.setPassword("wrong-pass");

        User user = new User();
        user.setId("u-1");
        user.setPhone(req.getPhone());
        user.setPassword("$2a$10$0OcYqLaXx3Di8Q2REwW65eR0r4Vjzi10BGSAdoo6gWQBaIjXImQxG");

        when(userRepository.selectOne(any(LambdaQueryWrapper.class))).thenReturn(user);

        assertThrows(BusinessException.class, () -> userService.login(req));
        verify(userRepository, never()).updateById(any(User.class));
    }

    @Test
    void register_shouldRejectDuplicatePhone() {
        RegisterReq req = new RegisterReq();
        req.setPhone("13800138000");
        req.setPassword("123456");
        req.setNickname("bob");

        when(userRepository.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);

        assertThrows(BusinessException.class, () -> userService.register(req));
        verify(userRepository, never()).insert(any(User.class));
        verify(tenantProvisionClient, never()).provision(anyString(), anyString(), any());
    }

    // Implements [T3/P2]：注册经租户开通返回真实 tenant_id，密码入库前 BCrypt 哈希
    @Test
    void register_shouldHashPasswordAndWriteProvisionedTenant() {
        RegisterReq req = new RegisterReq();
        req.setPhone("13800138000");
        req.setPassword("123456");
        req.setNickname("bob");

        when(userRepository.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);
        when(tenantProvisionClient.provision(anyString(), eq("bob"), isNull())).thenReturn("t-personal");

        userService.register(req);

        ArgumentCaptor<String> passwordCaptor = ArgumentCaptor.forClass(String.class);
        verify(userRepository).insertWithTenant(anyString(), eq("t-personal"), anyString(),
                eq(req.getPhone()), passwordCaptor.capture(), eq("bob"));
        assertNotNull(passwordCaptor.getValue());
        assertTrue(passwordCaptor.getValue().startsWith("$2"));
    }

    // Implements [T3/P2]：注册携带 tenantId 时把目标租户透传给开通接口并按返回值写入
    @Test
    void register_shouldPassRequestedTenantIdToProvision() {
        RegisterReq req = new RegisterReq();
        req.setPhone("13800138000");
        req.setPassword("123456");
        req.setNickname("bob");
        req.setTenantId("t-join");

        when(userRepository.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);
        when(tenantProvisionClient.provision(anyString(), eq("bob"), eq("t-join"))).thenReturn("t-join");

        userService.register(req);

        verify(userRepository).insertWithTenant(anyString(), eq("t-join"), anyString(),
                eq(req.getPhone()), anyString(), eq("bob"));
    }

    @Test
    void getProfile_shouldReturnProfileWithoutPassword() {
        User user = new User();
        user.setId("u-1");
        user.setGlobalUserId("gu-1");
        user.setPhone("13800138000");
        user.setNickname("alice");
        user.setPassword("$2a$10$secret");
        when(userRepository.selectById("u-1")).thenReturn(user);

        UserProfileResp resp = userService.getProfile("u-1");

        assertEquals("u-1", resp.getUserId());
        assertEquals("gu-1", resp.getGlobalUserId());
        assertEquals("13800138000", resp.getPhone());
        assertEquals("alice", resp.getNickname());
    }

    @Test
    void getProfile_shouldThrowWhenUserNotFound() {
        when(userRepository.selectById("missing")).thenReturn(null);

        assertThrows(BusinessException.class, () -> userService.getProfile("missing"));
    }

    @Test
    void changePassword_shouldUpdateWhenOldPasswordMatches() {
        User user = new User();
        user.setId("u-1");
        user.setPassword(new BCryptPasswordEncoder().encode("oldPass123"));
        when(userRepository.selectById("u-1")).thenReturn(user);

        ChangePasswordReq req = new ChangePasswordReq();
        req.setOldPassword("oldPass123");
        req.setNewPassword("newPass456");

        userService.changePassword("u-1", req);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).updateById(captor.capture());
        assertTrue(new BCryptPasswordEncoder().matches("newPass456", captor.getValue().getPassword()));
    }

    @Test
    void changePassword_shouldFailWhenOldPasswordIncorrect() {
        User user = new User();
        user.setId("u-1");
        user.setPassword(new BCryptPasswordEncoder().encode("oldPass123"));
        when(userRepository.selectById("u-1")).thenReturn(user);

        ChangePasswordReq req = new ChangePasswordReq();
        req.setOldPassword("wrongPass");
        req.setNewPassword("newPass456");

        BusinessException ex = assertThrows(BusinessException.class, () -> userService.changePassword("u-1", req));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
        verify(userRepository, never()).updateById(any(User.class));
    }

    @Test
    void changePassword_shouldFailWhenUserNotFound() {
        when(userRepository.selectById("missing")).thenReturn(null);

        ChangePasswordReq req = new ChangePasswordReq();
        req.setOldPassword("oldPass123");
        req.setNewPassword("newPass456");

        assertThrows(BusinessException.class, () -> userService.changePassword("missing", req));
        verify(userRepository, never()).updateById(any(User.class));
    }

    @Test
    void updateProfile_shouldFailWhenPhoneDuplicated() {
        User user = new User();
        user.setId("u-1");
        user.setPhone("13800138000");
        user.setNickname("alice");
        when(userRepository.selectById("u-1")).thenReturn(user);
        when(userRepository.selectCount(any(LambdaQueryWrapper.class))).thenReturn(1L);

        UserUpdateReq req = new UserUpdateReq();
        req.setPhone("13900139000");

        BusinessException ex = assertThrows(BusinessException.class, () -> userService.updateProfile("u-1", req));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
        verify(userRepository, never()).updateById(any(User.class));
    }

    @Test
    void updateProfile_shouldUpdateNicknameAndPhoneWhenUnique() {
        User user = new User();
        user.setId("u-1");
        user.setPhone("13800138000");
        user.setNickname("alice");
        when(userRepository.selectById("u-1")).thenReturn(user);
        when(userRepository.selectCount(any(LambdaQueryWrapper.class))).thenReturn(0L);

        UserUpdateReq req = new UserUpdateReq();
        req.setPhone("13900139000");
        req.setNickname("bob");

        userService.updateProfile("u-1", req);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).updateById(captor.capture());
        assertEquals("13900139000", captor.getValue().getPhone());
        assertEquals("bob", captor.getValue().getNickname());
    }

    @Test
    void deactivate_shouldSoftDeleteAndPreventRelogin() {
        User user = new User();
        user.setId("u-1");
        user.setPhone("13800138000");
        when(userRepository.selectById("u-1")).thenReturn(user);

        userService.deactivate("u-1");

        // 软删除：调用 deleteById 触发 MyBatis-Plus 逻辑删除
        verify(userRepository).deleteById("u-1");

        // 注销后用户记录被逻辑删除，登录查询返回空 -> 拒绝登录
        when(userRepository.selectOne(any(LambdaQueryWrapper.class))).thenReturn(null);
        LoginReq loginReq = new LoginReq();
        loginReq.setPhone("13800138000");
        loginReq.setPassword("123456");
        assertThrows(BusinessException.class, () -> userService.login(loginReq));
    }
}

package com.aiot.device.aspect;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.device.annotation.RequirePlatformRole;
import com.aiot.device.security.PlatformRoleService;
import com.aiot.device.utils.UserContext;
import org.aspectj.lang.JoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

class RequirePlatformRoleAspectTest {

    private final RequirePlatformRole annotation = resolveAnnotation();

    @AfterEach
    void cleanUserContext() {
        UserContext.remove();
    }

    @Test
    void shouldPassWhenPhoneInWhitelist() {
        RequirePlatformRoleAspect aspect = new RequirePlatformRoleAspect(new PlatformRoleService("13900000000"));
        UserContext.set(new UserContext.UserInfo("user-admin", "13900000000"));

        aspect.before(mock(JoinPoint.class), annotation);
    }

    @Test
    void shouldForbidWhenPhoneNotInWhitelist() {
        RequirePlatformRoleAspect aspect = new RequirePlatformRoleAspect(new PlatformRoleService("13900000000"));
        UserContext.set(new UserContext.UserInfo("user-owner", "13800000000"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aspect.before(mock(JoinPoint.class), annotation));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
        assertEquals("需要平台管理员权限", ex.getMessage());
    }

    @Test
    void shouldForbidWhenWhitelistEmpty() {
        RequirePlatformRoleAspect aspect = new RequirePlatformRoleAspect(new PlatformRoleService(""));
        UserContext.set(new UserContext.UserInfo("user-owner", "13900000000"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aspect.before(mock(JoinPoint.class), annotation));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void shouldUnauthorizedWhenNoUserContext() {
        RequirePlatformRoleAspect aspect = new RequirePlatformRoleAspect(new PlatformRoleService("13900000000"));
        UserContext.remove();

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aspect.before(mock(JoinPoint.class), annotation));
        assertEquals(ResultCode.UNAUTHORIZED, ex.getResultCode());
    }

    private RequirePlatformRole resolveAnnotation() {
        try {
            return FakeController.class.getDeclaredMethod("createProduct").getAnnotation(RequirePlatformRole.class);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    static class FakeController {
        @RequirePlatformRole
        public void createProduct() {
        }
    }
}

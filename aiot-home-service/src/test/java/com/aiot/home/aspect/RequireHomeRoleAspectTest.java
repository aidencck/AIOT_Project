package com.aiot.home.aspect;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.home.annotation.RequireHomeRole;
import com.aiot.home.service.HomeCacheManager;
import com.aiot.home.utils.UserContext;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

import java.lang.annotation.Annotation;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 家庭角色鉴权切面测试：覆盖未登录 / 非成员 / 权限不足 / 权限足够。
 */
class RequireHomeRoleAspectTest {

    private HomeCacheManager homeCacheManager;
    private RequireHomeRoleAspect aspect;
    private JoinPoint joinPoint;

    @BeforeEach
    void setUp() {
        homeCacheManager = mock(HomeCacheManager.class);
        aspect = new RequireHomeRoleAspect();
        ReflectionTestUtils.setField(aspect, "homeCacheManager", homeCacheManager);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("homeId", "h-1"));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        MethodSignature signature = mock(MethodSignature.class);
        when(signature.getParameterNames()).thenReturn(new String[0]);
        joinPoint = mock(JoinPoint.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.getArgs()).thenReturn(new Object[0]);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
        UserContext.remove();
    }

    private RequireHomeRole rule(int minRole) {
        return new RequireHomeRole() {
            @Override
            public int minRole() {
                return minRole;
            }

            @Override
            public String homeIdParam() {
                return "homeId";
            }

            @Override
            public Class<? extends Annotation> annotationType() {
                return RequireHomeRole.class;
            }
        };
    }

    @Test
    void shouldRejectWhenNotLoggedIn() {
        UserContext.remove();

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aspect.doBefore(joinPoint, rule(3)));
        assertEquals(ResultCode.UNAUTHORIZED, ex.getResultCode());
    }

    @Test
    void shouldRejectWhenUserNotMember() {
        UserContext.set(new UserContext.UserInfo("outsider", "outsider", "13800138000"));
        when(homeCacheManager.getUserRole("h-1", "outsider")).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aspect.doBefore(joinPoint, rule(3)));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void shouldRejectWhenRoleInsufficient() {
        UserContext.set(new UserContext.UserInfo("u-1", "u-1", "13800138000"));
        when(homeCacheManager.getUserRole("h-1", "u-1")).thenReturn(3);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aspect.doBefore(joinPoint, rule(2)));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
    }

    @Test
    void shouldPassWhenRoleSufficient() {
        UserContext.set(new UserContext.UserInfo("u-1", "u-1", "13800138000"));
        when(homeCacheManager.getUserRole("h-1", "u-1")).thenReturn(3);

        assertDoesNotThrow(() -> aspect.doBefore(joinPoint, rule(3)));
    }
}

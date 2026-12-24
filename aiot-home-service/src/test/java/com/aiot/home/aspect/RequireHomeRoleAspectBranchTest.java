package com.aiot.home.aspect;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.home.annotation.RequireHomeRole;
import com.aiot.home.dto.RoomCreateReq;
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
 * 家庭角色鉴权切面补充分支：homeId 提取来源（路径变量/请求参数/请求体 DTO）与缺失/越权拒绝。
 */
class RequireHomeRoleAspectBranchTest {

    private HomeCacheManager homeCacheManager;
    private RequireHomeRoleAspect aspect;

    @BeforeEach
    void setUp() {
        homeCacheManager = mock(HomeCacheManager.class);
        aspect = new RequireHomeRoleAspect();
        ReflectionTestUtils.setField(aspect, "homeCacheManager", homeCacheManager);
        UserContext.set(new UserContext.UserInfo("u-1", "u-1", "13800138000"));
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

    private JoinPoint joinPointWithArgs(String[] paramNames, Object... args) {
        MethodSignature signature = mock(MethodSignature.class);
        when(signature.getParameterNames()).thenReturn(paramNames);
        JoinPoint joinPoint = mock(JoinPoint.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(joinPoint.getArgs()).thenReturn(args);
        return joinPoint;
    }

    @Test
    void rejectsWhenRequestContextMissing() {
        RequestContextHolder.resetRequestAttributes();

        BusinessException ex = assertThrows(BusinessException.class,
                () -> aspect.doBefore(joinPointWithArgs(new String[0]), rule(3)));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
    }

    @Test
    void resolvesHomeIdFromRequestParameter() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addParameter("homeId", "h-param");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        when(homeCacheManager.getUserRole("h-param", "u-1")).thenReturn(3);

        assertDoesNotThrow(() -> aspect.doBefore(joinPointWithArgs(new String[0]), rule(3)));
    }

    @Test
    void resolvesHomeIdFromRequestBodyDto() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("other", "x"));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        RoomCreateReq body = new RoomCreateReq();
        body.setHomeId("h-body");
        when(homeCacheManager.getUserRole("h-body", "u-1")).thenReturn(2);

        assertDoesNotThrow(() -> aspect.doBefore(joinPointWithArgs(new String[]{"req"}, body), rule(3)));
    }

    @Test
    void rejectsWhenHomeIdCannotBeResolved() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        // arg 无 getHomeId() getter -> 无法提取
        BusinessException ex = assertThrows(BusinessException.class,
                () -> aspect.doBefore(joinPointWithArgs(new String[]{"n"}, 42), rule(3)));
        assertEquals(ResultCode.VALIDATE_FAILED, ex.getResultCode());
    }

    @Test
    void fallsThroughWhenPathVariablePresentButMissingKey() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE, Map.of("roomId", "r-1"));
        request.addParameter("homeId", "h-2");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        when(homeCacheManager.getUserRole("h-2", "u-1")).thenReturn(3);

        assertDoesNotThrow(() -> aspect.doBefore(joinPointWithArgs(new String[0]), rule(3)));
    }
}

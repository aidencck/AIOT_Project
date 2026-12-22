package com.aiot.device.aspect;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.device.annotation.RequirePlatformRole;
import com.aiot.device.security.PlatformRoleService;
import com.aiot.device.utils.UserContext;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 平台角色鉴权切面：拦截标注 {@link RequirePlatformRole} 的写端点，
 * 在方法执行前校验当前登录用户是否属平台管理员（阶段一，fail-closed）。
 */
@Slf4j
@Aspect
@Component
@Order(10)
public class RequirePlatformRoleAspect {

    private final PlatformRoleService platformRoleService;

    public RequirePlatformRoleAspect(PlatformRoleService platformRoleService) {
        this.platformRoleService = platformRoleService;
    }

    @Before("@annotation(requirePlatformRole)")
    public void before(JoinPoint joinPoint, RequirePlatformRole requirePlatformRole) {
        UserContext.UserInfo user = UserContext.get();
        if (user == null || !StringUtils.hasText(user.getUserId())) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "缺少用户身份上下文");
        }
        if (!platformRoleService.isPlatformAdmin(user.getPhone())) {
            throw new BusinessException(ResultCode.FORBIDDEN, requirePlatformRole.denyMessage());
        }
    }
}

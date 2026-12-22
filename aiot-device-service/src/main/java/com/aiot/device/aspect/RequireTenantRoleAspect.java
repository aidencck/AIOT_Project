package com.aiot.device.aspect;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.device.annotation.RequireTenantRole;
import com.aiot.device.repository.TenantMemberRepository;
import com.aiot.device.utils.UserContext;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

import java.lang.reflect.Method;
import java.util.Map;

/**
 * 租户角色鉴权切面（Implements [T3/P2]）：拦截标注 {@link RequireTenantRole} 的方法，
 * 在方法执行前校验当前登录用户在目标租户中的角色（数据源 = aiot_cloud.tenant_member）。
 *
 * <p>fail-closed：缺少用户身份 → 401；无法解析 tenantId → 400；非租户成员 → 403；
 * 角色不足（角色数字 &gt; minRole）→ 403。</p>
 */
@Slf4j
@Aspect
@Component
@Order(10)
public class RequireTenantRoleAspect {

    private final TenantMemberRepository tenantMemberRepository;

    public RequireTenantRoleAspect(TenantMemberRepository tenantMemberRepository) {
        this.tenantMemberRepository = tenantMemberRepository;
    }

    @Before("@annotation(requireTenantRole)")
    public void before(JoinPoint joinPoint, RequireTenantRole requireTenantRole) {
        UserContext.UserInfo user = UserContext.get();
        if (user == null || !StringUtils.hasText(user.getUserId())) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "缺少用户身份上下文");
        }
        String tenantId = extractTenantId(joinPoint, requireTenantRole.tenantIdParam());
        if (!StringUtils.hasText(tenantId)) {
            throw new BusinessException(ResultCode.VALIDATE_FAILED, "缺少租户标识，无法鉴权");
        }
        Integer role = tenantMemberRepository.selectRole(tenantId, user.getUserId());
        if (role == null) {
            log.warn("租户鉴权拦截: 用户 {} 不是租户 {} 的成员", user.getUserId(), tenantId);
            throw new BusinessException(ResultCode.FORBIDDEN, "不是该租户成员");
        }
        if (role > requireTenantRole.minRole()) {
            log.warn("租户鉴权拦截: 用户 {} 在租户 {} 的角色为 {}, 要求的最小角色为 {}",
                    user.getUserId(), tenantId, role, requireTenantRole.minRole());
            throw new BusinessException(ResultCode.FORBIDDEN, requireTenantRole.denyMessage());
        }
    }

    /** 依次尝试从 Path Variable、Query/Body 提取 tenantId。 */
    private String extractTenantId(JoinPoint joinPoint, String paramName) {
        if (!StringUtils.hasText(paramName)) {
            return null;
        }
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes != null) {
            HttpServletRequest request = attributes.getRequest();
            Object uriVars = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
            if (uriVars instanceof Map<?, ?> pathVariables) {
                Object pathValue = pathVariables.get(paramName);
                if (pathValue instanceof String pathStr && StringUtils.hasText(pathStr)) {
                    return pathStr;
                }
            }
            String requestParam = request.getParameter(paramName);
            if (StringUtils.hasText(requestParam)) {
                return requestParam;
            }
        } else {
            log.debug("RequestAttributes 缺失，跳过 request 层参数提取");
        }

        Object[] args = joinPoint.getArgs();
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String[] parameterNames = signature.getParameterNames();
        if (parameterNames == null) {
            return null;
        }
        for (int i = 0; i < parameterNames.length; i++) {
            if (StringUtils.hasText(parameterNames[i]) && parameterNames[i].equals(paramName) && args[i] instanceof String value) {
                return value;
            }
            Object arg = args[i];
            if (arg == null) {
                continue;
            }
            try {
                Method getter = arg.getClass().getMethod("get" + capitalizeFirst(paramName));
                Object value = getter.invoke(arg);
                if (value instanceof String str && StringUtils.hasText(str)) {
                    return str;
                }
            } catch (Exception ignored) {
                // 该参数没有对应 getter，忽略
            }
        }
        return null;
    }

    private String capitalizeFirst(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        if (value.length() == 1) {
            return value.toUpperCase();
        }
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }
}

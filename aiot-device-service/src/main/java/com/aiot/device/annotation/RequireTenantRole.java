package com.aiot.device.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 租户角色鉴权注解（Implements [T3/P2]）。
 *
 * <p>标注于租户成员管理与切换端点上，由 {@code RequireTenantRoleAspect} 在方法执行前
 * 校验当前登录用户在指定租户中的角色。角色约定与家庭角色一致：数字越小权限越大
 * （1-OWNER / 2-ADMIN / 3-MEMBER，见 {@link com.aiot.device.model.TenantRole}）。</p>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireTenantRole {

    /** 要求的最小权限角色（数字越小权限越大）。 */
    int minRole() default 3;

    /** 拒绝提示语。 */
    String denyMessage() default "租户权限不足";

    /** 从请求中提取 tenantId 的参数名（Path/Query/Body）。 */
    String tenantIdParam() default "tenantId";
}

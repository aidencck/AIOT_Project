package com.aiot.device.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 平台角色授权注解（阶段一：平台管理员白名单）。
 * <p>
 * 标注于平台目录（产品 / 物模型）等仅平台管理员可操作的写端点上，由
 * {@code com.aiot.device.aspect.RequirePlatformRoleAspect} 在方法执行前校验当前登录用户
 * 是否属平台管理员。角色判据与角色源见
 * {@code com.aiot.device.security.PlatformRoleService}（fail-closed）。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePlatformRole {

    String denyMessage() default "需要平台管理员权限";
}

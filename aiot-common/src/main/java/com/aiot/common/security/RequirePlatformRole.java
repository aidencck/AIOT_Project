package com.aiot.common.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 平台角色授权注解（阶段一：平台管理员白名单，下沉至 aiot-common 供各服务复用）。
 * <p>
 * 标注于平台目录（产品 / 物模型）及运维域（告警 / 工单 / AI 控制面）等仅平台管理员可操作的
 * 写端点上，由 {@link RequirePlatformRoleAspect} 在方法执行前校验当前登录用户是否属平台管理员。
 * 角色判据与角色源见 {@link PlatformRoleService}（fail-closed）。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequirePlatformRole {

    String denyMessage() default "需要平台管理员权限";
}

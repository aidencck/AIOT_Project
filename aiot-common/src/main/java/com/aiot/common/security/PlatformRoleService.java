package com.aiot.common.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 平台角色源（阶段一：静态配置角色源，fail-closed，下沉至 aiot-common 供各服务复用）。
 * <p>
 * 平台目录（产品 / 物模型）与运维域（告警 / 工单 / AI 控制面）写操作仅平台管理员可用。
 * 阶段一以手机号白名单（配置项 {@code aiot.security.platform.admin-phones}，逗号分隔）作为角色判据；
 * 白名单为空时 {@link #isPlatformAdmin(String)} 恒返回 false（fail-closed：宁可拒绝、不误放）。
 * <p>
 * 演进路径（阶段二：DB 角色列 + JWT role claim + 网关透传）见
 * docs/adr/0005-platform-role-access-control.md。
 */
@Component
public class PlatformRoleService {

    private final Set<String> adminPhones;

    public PlatformRoleService(@Value("${aiot.security.platform.admin-phones:}") String adminPhones) {
        this.adminPhones = StringUtils.hasText(adminPhones)
                ? Arrays.stream(adminPhones.split(","))
                        .map(String::trim)
                        .filter(StringUtils::hasText)
                        .collect(Collectors.toUnmodifiableSet())
                : Set.of();
    }

    /**
     * 判定手机号是否为平台管理员。
     *
     * @param phone 登录手机号（本项目稳定登录标识）
     * @return true 仅当 phone 非空且命中白名单；白名单为空时恒 false
     */
    public boolean isPlatformAdmin(String phone) {
        return StringUtils.hasText(phone) && adminPhones.contains(phone);
    }
}

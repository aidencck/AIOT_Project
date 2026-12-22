package com.aiot.device.model;

/**
 * 租户级角色（Implements [T3/P2]）。
 *
 * <p>与家庭角色约定一致：数字越小权限越大。用于租户成员管理与租户切换的鉴权，
 * 由 {@code com.aiot.device.annotation.RequireTenantRole} + 切面消费 {@link #getCode()}。</p>
 */
public enum TenantRole {

    /** 租户所有者（最高权限，可管理成员与角色）。 */
    OWNER(1, "所有者"),

    /** 租户管理员（可增删成员）。 */
    ADMIN(2, "管理员"),

    /** 租户普通成员（只读成员列表、可切换进入租户）。 */
    MEMBER(3, "成员");

    private final int code;
    private final String desc;

    TenantRole(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public int getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    /** 角色编码是否合法（1/2/3）。 */
    public static boolean isValidCode(Integer code) {
        return fromCode(code) != null;
    }

    public static TenantRole fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (TenantRole role : values()) {
            if (role.code == code) {
                return role;
            }
        }
        return null;
    }
}

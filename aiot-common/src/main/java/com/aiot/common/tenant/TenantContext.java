package com.aiot.common.tenant;

/**
 * 租户上下文（ThreadLocal）。
 *
 * <p>D4 多租户隔离模型中租户的唯一来源：由 {@code GatewayHeaderAuthInterceptor} 从
 * {@code X-Tenant-Id} 头或 JWT {@code tenant_id} claim 绑定，并在请求结束后清理。
 * 无租户上下文时表示「旁路语义」——数据层拦截器不追加租户条件，保持既有行为。</p>
 */
public final class TenantContext {

    /** 透传/存储租户标识的请求头名。 */
    public static final String HEADER = "X-Tenant-Id";

    /** 默认租户（平台级，无明确租户时的回落值）。 */
    public static final String DEFAULT_TENANT = "platform";

    private static final ThreadLocal<String> CTX = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(String tenantId) {
        CTX.set(tenantId);
    }

    /** 返回当前租户 ID；无上下文时返回 {@code null}。 */
    public static String get() {
        return CTX.get();
    }

    /** 返回当前租户 ID；无上下文或空白时返回 {@link #DEFAULT_TENANT}。 */
    public static String getOrDefault() {
        String t = CTX.get();
        return (t == null || t.isBlank()) ? DEFAULT_TENANT : t;
    }

    public static void clear() {
        CTX.remove();
    }
}

package com.aiot.common.tenant;

import com.baomidou.mybatisplus.extension.plugins.handler.TenantLineHandler;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.StringValue;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * MyBatis-Plus 多租户行级拦截规则（D4 数据层强制隔离）。
 *
 * <p>由 {@code TenantLineInnerInterceptor} 调用：为 SELECT/INSERT/UPDATE/DELETE 自动追加
 * {@code tenant_id = <当前租户>}；无租户上下文时旁路（保持后台/系统路径既有行为，回归不破）。</p>
 */
@Slf4j
public class AiotTenantLineHandler implements TenantLineHandler {

    /** 默认忽略表：租户主数据表与 Flyway 元数据表不参与租户过滤。 */
    private static final Set<String> DEFAULT_IGNORE_TABLES = Set.of("tenant", "flyway_schema_history");

    /** 租户列名（SSOT）。 */
    private static final String TENANT_ID_COLUMN = "tenant_id";

    private final Set<String> ignoreTables;

    /**
     * @param extraIgnoreTables 额外忽略表（可为 null/空）；表名统一小写比较，大小写不敏感。
     */
    public AiotTenantLineHandler(Set<String> extraIgnoreTables) {
        Set<String> tables = new HashSet<>(DEFAULT_IGNORE_TABLES);
        if (extraIgnoreTables != null) {
            for (String table : extraIgnoreTables) {
                if (StringUtils.hasText(table)) {
                    tables.add(table.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        this.ignoreTables = Collections.unmodifiableSet(tables);
    }

    // Implements [D4/W2.4] 当前租户；无上下文时回落默认租户（仅供实际拼接条件时使用）
    @Override
    public Expression getTenantId() {
        return new StringValue(TenantContext.getOrDefault());
    }

    @Override
    public String getTenantIdColumn() {
        return TENANT_ID_COLUMN;
    }

    // Implements [D4/W2.4] 无租户上下文 → 忽略所有表（旁路）；有上下文 → 仅忽略白名单表
    @Override
    public boolean ignoreTable(String tableName) {
        String tenant = TenantContext.get();
        if (!StringUtils.hasText(tenant)) {
            return true;
        }
        return tableName != null && ignoreTables.contains(tableName.toLowerCase(Locale.ROOT));
    }
}

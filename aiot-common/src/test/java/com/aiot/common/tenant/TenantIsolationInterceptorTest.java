package com.aiot.common.tenant;

import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Implements [D4/W2.4] 越权机械阻断的确定性证据：真实装配 MyBatis-Plus
 * {@link TenantLineInnerInterceptor}，断言 SQL 层被追加 {@code tenant_id = <current>}，
 * 且无租户上下文时旁路（不追加条件）。
 *
 * <p>该测试不依赖外部数据库/服务，可在 CI 中稳定运行，作为「跨租户越权测试=0」的可执行判据。</p>
 */
class TenantIsolationInterceptorTest {

    private final TenantLineInnerInterceptor interceptor =
            new TenantLineInnerInterceptor(new AiotTenantLineHandler(Set.of()));

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private String rewrite(String sql) throws Exception {
        MappedStatement ms = mock(MappedStatement.class);
        when(ms.getId()).thenReturn("com.aiot.demo.mapper.DemoMapper.select");
        BoundSql boundSql = new BoundSql(new Configuration(), sql, Collections.<ParameterMapping>emptyList(), null);
        interceptor.beforeQuery(null, ms, null, null, null, boundSql);
        return boundSql.getSql();
    }

    @Test
    void shouldAppendTenantConditionOnSelectWhenContextPresent() throws Exception {
        TenantContext.set("acme");

        String rewritten = rewrite("SELECT * FROM home_info WHERE id = ?");

        assertTrue(rewritten.contains("tenant_id = 'acme'"), () -> "未追加租户条件: " + rewritten);
    }

    @Test
    void shouldBypassWhenNoTenantContext() throws Exception {
        String rewritten = rewrite("SELECT * FROM home_info WHERE id = ?");

        assertFalse(rewritten.contains("tenant_id"), () -> "无上下文不应追加租户条件: " + rewritten);
    }

    @Test
    void shouldIsolateSelectAcrossDifferentTenants() throws Exception {
        TenantContext.set("tenant-a");
        String sqlA = rewrite("SELECT id FROM device_info WHERE id = ?");

        TenantContext.set("tenant-b");
        String sqlB = rewrite("SELECT id FROM device_info WHERE id = ?");

        assertTrue(sqlA.contains("'tenant-a'"), sqlA);
        assertTrue(sqlB.contains("'tenant-b'"), sqlB);
        assertFalse(sqlA.contains("'tenant-b'"), "租户 A 的 SQL 不得携带租户 B 条件");
    }

    @Test
    void shouldIsolateInsert() throws Exception {
        TenantContext.set("acme");

        String rewritten = rewrite("INSERT INTO home_info (id, name) VALUES (?, ?)");

        assertTrue(rewritten.contains("tenant_id"), rewritten);
        assertTrue(rewritten.contains("'acme'"), rewritten);
    }

    @Test
    void shouldIgnoreTenantMasterTable() throws Exception {
        TenantContext.set("acme");

        String rewritten = rewrite("SELECT * FROM tenant WHERE id = ?");

        assertFalse(rewritten.contains("tenant_id ="), () -> "tenant 主数据表应被忽略: " + rewritten);
    }
}

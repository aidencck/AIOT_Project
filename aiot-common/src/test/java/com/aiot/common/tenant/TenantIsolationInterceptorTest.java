package com.aiot.common.tenant;

import com.aiot.common.security.RequestUserContext;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
        RequestUserContext.remove();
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

    // ---- Implements [T2]：自助开通租户的跨租户越权 100% 拦截（可机检） ----

    /**
     * 自助开通产生的租户（A）访问「他租户（B）资源」的各类语句，必须逐条被强制追加
     * {@code tenant_id = A}，即越权集合拦截率 = 100%（无放行）。
     */
    @Test
    void selfServiceTenantCrossTenantAccessShouldBeIntercepted100Percent() throws Exception {
        String selfServiceTenant = "tenant-a-self-service";
        String victimResource = "victim-resource-of-tenant-b";
        List<String> crossTenantStatements = List.of(
                "SELECT * FROM device_info WHERE id = '" + victimResource + "'",
                "SELECT * FROM home_info WHERE id = '" + victimResource + "'",
                "UPDATE device_info SET status = 1 WHERE id = '" + victimResource + "'",
                "DELETE FROM home_info WHERE id = '" + victimResource + "'"
        );

        int total = crossTenantStatements.size();
        int blocked = 0;
        for (String sql : crossTenantStatements) {
            TenantContext.set(selfServiceTenant);
            String rewritten = rewrite(sql);
            // 逐条断言：越权语句被强制追加自助租户条件（行级过滤 → 无法命中他租户行）
            boolean isBlocked = rewritten.contains("tenant_id = '" + selfServiceTenant + "'");
            assertTrue(isBlocked, () -> "跨租户越权语句未被拦截: " + sql + " -> " + rewritten);
            if (isBlocked) {
                blocked++;
            }
        }

        assertEquals(total, blocked, "越权集合逐条拦截，无放行");
        assertEquals(1.0d, (double) blocked / total, "跨租户越权拦截率必须为 100%");
    }

    /** 自助开通租户（A）的查询条件恒为 A，不得注入他租户（B）条件，故无法命中 B 的行。 */
    @Test
    void selfServiceTenantShouldNotMatchOtherTenantRows() throws Exception {
        TenantContext.set("tenant-a-self-service");

        String sqlForA = rewrite("SELECT id FROM device_info WHERE id = 'victim-resource-of-tenant-b'");

        assertTrue(sqlForA.contains("tenant_id = 'tenant-a-self-service'"), sqlForA);
        assertFalse(sqlForA.contains("tenant_id = 'tenant-b'"), () -> "不得注入他租户条件: " + sqlForA);
    }

    /** 已鉴权（自助开通）用户缺 X-Tenant-Id：fail-closed 硬拒绝，不得放行为越权旁路。 */
    @Test
    void selfServiceAuthenticatedUserWithoutTenantHeaderShouldFailClosed() {
        RequestUserContext.set(new RequestUserContext.UserInfo("u-self-service", "13800000000"));

        assertThrows(IllegalStateException.class,
                () -> rewrite("SELECT * FROM device_info WHERE id = 'victim-resource-of-tenant-b'"));
    }
}

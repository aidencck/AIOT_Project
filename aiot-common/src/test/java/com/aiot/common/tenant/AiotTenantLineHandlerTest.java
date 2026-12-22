package com.aiot.common.tenant;

import com.aiot.common.security.RequestUserContext;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.StringValue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiotTenantLineHandlerTest {

    private final AiotTenantLineHandler handler = new AiotTenantLineHandler(Set.of());

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        RequestUserContext.remove();
    }

    @Test
    void shouldExposeTenantIdColumn() {
        assertEquals("tenant_id", handler.getTenantIdColumn());
    }

    @Test
    void shouldIgnoreAllTablesWhenNoTenantContext() {
        // 无租户上下文且无请求身份（纯后台/系统线程）→ 旁路，所有表均忽略（保持既有行为）
        assertTrue(handler.ignoreTable("home"));
        assertTrue(handler.ignoreTable("device"));
        assertTrue(handler.ignoreTable("tenant"));
    }

    @Test
    void shouldFailClosedWhenAuthenticatedRequestMissingTenantHeader() {
        // 携带已鉴权请求身份但缺 X-Tenant-Id → fail-closed，拒绝旁路
        RequestUserContext.set(new RequestUserContext.UserInfo("u-1", "13800000000"));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> handler.ignoreTable("home"));
        assertTrue(ex.getMessage().contains(TenantContext.HEADER));
    }

    @Test
    void shouldReturnTrueForIgnoredTableAndFalseForBusinessTableWhenTenantPresent() {
        TenantContext.set("home-001");

        assertTrue(handler.ignoreTable("tenant"));
        assertTrue(handler.ignoreTable("flyway_schema_history"));
        assertFalse(handler.ignoreTable("home"));
        assertFalse(handler.ignoreTable("device"));
    }

    @Test
    void shouldIgnoreDefaultTablesAndIgnoreBusinessTable() {
        TenantContext.set("home-001");

        assertTrue(handler.ignoreTable("tenant"));
        assertTrue(handler.ignoreTable("flyway_schema_history"));
        // 大小写不敏感
        assertTrue(handler.ignoreTable("TENANT"));
        // 业务表不忽略
        assertFalse(handler.ignoreTable("home"));
        assertFalse(handler.ignoreTable("device"));
    }

    @Test
    void shouldHonorExtraIgnoreTables() {
        AiotTenantLineHandler custom = new AiotTenantLineHandler(Set.of("sys_dict", " Sys_Config "));
        TenantContext.set("home-001");

        assertTrue(custom.ignoreTable("sys_dict"));
        assertTrue(custom.ignoreTable("sys_config"));
        assertFalse(custom.ignoreTable("home"));
    }

    @Test
    void shouldReturnCurrentTenantForTenantId() {
        TenantContext.set("home-001");

        Expression expression = handler.getTenantId();

        assertTrue(expression instanceof StringValue);
        assertEquals("home-001", ((StringValue) expression).getValue());
    }

    @Test
    void shouldFallbackToDefaultTenantWhenNoContext() {
        Expression expression = handler.getTenantId();

        assertEquals(TenantContext.DEFAULT_TENANT, ((StringValue) expression).getValue());
    }
}

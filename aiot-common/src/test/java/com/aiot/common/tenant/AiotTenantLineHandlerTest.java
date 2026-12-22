package com.aiot.common.tenant;

import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.StringValue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiotTenantLineHandlerTest {

    private final AiotTenantLineHandler handler = new AiotTenantLineHandler(Set.of());

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void shouldExposeTenantIdColumn() {
        assertEquals("tenant_id", handler.getTenantIdColumn());
    }

    @Test
    void shouldIgnoreAllTablesWhenNoTenantContext() {
        // 无租户上下文 → 旁路，所有表均忽略（保持既有行为）
        assertTrue(handler.ignoreTable("home"));
        assertTrue(handler.ignoreTable("device"));
        assertTrue(handler.ignoreTable("tenant"));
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

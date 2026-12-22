package com.aiot.common.tenant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TenantContextTest {

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void shouldReturnNullWhenNoContext() {
        assertNull(TenantContext.get());
    }

    @Test
    void shouldSetAndGetTenant() {
        TenantContext.set("home-001");

        assertEquals("home-001", TenantContext.get());
    }

    @Test
    void shouldReturnDefaultWhenContextIsNullOrBlank() {
        assertEquals(TenantContext.DEFAULT_TENANT, TenantContext.getOrDefault());

        TenantContext.set("   ");
        assertEquals(TenantContext.DEFAULT_TENANT, TenantContext.getOrDefault());
    }

    @Test
    void shouldReturnSetValueFromGetOrDefault() {
        TenantContext.set("org-acme");

        assertEquals("org-acme", TenantContext.getOrDefault());
    }

    @Test
    void shouldClearContext() {
        TenantContext.set("home-002");

        TenantContext.clear();

        assertNull(TenantContext.get());
        assertEquals(TenantContext.DEFAULT_TENANT, TenantContext.getOrDefault());
    }
}

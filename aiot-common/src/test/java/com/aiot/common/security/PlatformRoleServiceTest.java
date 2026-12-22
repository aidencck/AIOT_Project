package com.aiot.common.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlatformRoleServiceTest {

    @Test
    void shouldParseTrimAndDropEmptyEntries() {
        PlatformRoleService service = new PlatformRoleService("a, b ,,c");

        assertTrue(service.isPlatformAdmin("a"));
        assertTrue(service.isPlatformAdmin("b"));
        assertTrue(service.isPlatformAdmin("c"));
        assertFalse(service.isPlatformAdmin("d"));
    }

    @Test
    void shouldDenyAllWhenWhitelistBlank() {
        PlatformRoleService service = new PlatformRoleService("   ");

        assertFalse(service.isPlatformAdmin("13900000000"));
        assertFalse(service.isPlatformAdmin(""));
        assertFalse(service.isPlatformAdmin(null));
    }
}

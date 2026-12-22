package com.aiot.common.config;

import com.aiot.common.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RedisUtilsTenantKeyTest {

    // buildKey 不访问 RedisTemplate，构造可传 null，避免真实 Redis 连接
    private final RedisUtils redisUtils = new RedisUtils(null, null);

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void shouldKeepLegacyFormatWhenNoTenantContext() {
        assertEquals("aiot:auth:credential:gdev-1",
                redisUtils.buildKey("auth", "credential", "gdev-1"));
    }

    @Test
    void shouldKeepLegacyFormatWhenTenantIsBlank() {
        TenantContext.set("   ");

        assertEquals("aiot:auth:credential:gdev-1",
                redisUtils.buildKey("auth", "credential", "gdev-1"));
    }

    @Test
    void shouldPrefixTenantWhenContextPresent() {
        TenantContext.set("home-001");

        assertEquals("aiot:home-001:auth:credential:gdev-1",
                redisUtils.buildKey("auth", "credential", "gdev-1"));
    }
}

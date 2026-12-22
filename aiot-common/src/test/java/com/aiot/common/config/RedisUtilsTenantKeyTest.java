package com.aiot.common.config;

import com.aiot.common.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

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

    @Test
    void buildGlobalKeyShouldIgnoreTenantContext() {
        TenantContext.set("home-001");

        assertEquals("aiot:device:shadow:reported:gdev-1",
                redisUtils.buildGlobalKey("device", "shadow:reported", "gdev-1"));
    }

    @Test
    void buildGlobalKeyShouldMatchLegacyFormatWithoutTenant() {
        assertEquals("aiot:device:shadow:desired:gdev-1",
                redisUtils.buildGlobalKey("device", "shadow:desired", "gdev-1"));
    }

    /**
     * 回归护栏 [R6]：影子状态 Key 必须全局恒定。
     * 无论 TenantContext 有值还是无值，buildGlobalKey 返回的 Key 必须字节级完全相同，
     * 保证「HTTP 写 desired / Stream 消费写 reported」落到同一 Key，读写才能收敛。
     */
    @Test
    void shadowKeyShouldBeIdenticalWithOrWithoutTenantUsingGlobalKey() {
        String withoutTenant = redisUtils.buildGlobalKey("device", "shadow:desired", "dev-1");

        TenantContext.set("home-001");
        String withTenant = redisUtils.buildGlobalKey("device", "shadow:desired", "dev-1");

        assertEquals(withoutTenant, withTenant);
        assertEquals("aiot:device:shadow:desired:dev-1", withTenant);
    }

    /**
     * 否证护栏：证明「带租户前缀」的 buildKey 会让同一实体在两个路径下落到不同 Key，
     * 这正是影子收敛失败（shadow_converged_rate=0）的根因，故影子状态禁止使用 buildKey。
     */
    @Test
    void shadowKeyShouldDivergeAcrossTenantWhenUsingTenantScopedBuildKey() {
        String withoutTenant = redisUtils.buildKey("device", "shadow:desired", "dev-1");

        TenantContext.set("home-001");
        String withTenant = redisUtils.buildKey("device", "shadow:desired", "dev-1");

        assertNotEquals(withoutTenant, withTenant);
        assertEquals("aiot:device:shadow:desired:dev-1", withoutTenant);
        assertEquals("aiot:home-001:device:shadow:desired:dev-1", withTenant);
    }
}

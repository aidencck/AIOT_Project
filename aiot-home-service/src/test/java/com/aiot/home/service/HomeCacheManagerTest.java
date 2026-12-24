package com.aiot.home.service;

import com.aiot.common.config.RedisUtils;
import com.aiot.home.entity.HomeMember;
import com.aiot.home.repository.HomeMemberRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 家庭缓存管理测试：缓存重建、命中/未命中读取、单成员增删、整家庭失效。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class HomeCacheManagerTest {

    @Mock
    private RedisUtils redisUtils;

    @Mock
    private RedisTemplate<String, Object> redisTemplate;

    @Mock
    private HashOperations<String, Object, Object> hashOperations;

    @Mock
    private HomeMemberRepository homeMemberRepository;

    @InjectMocks
    private HomeCacheManager cacheManager;

    private static HomeMember member(String userId, Integer role) {
        HomeMember m = new HomeMember();
        m.setUserId(userId);
        m.setRole(role);
        return m;
    }

    @Test
    void reloadHomeMembersCache_writesHashAndTtl() {
        when(redisUtils.buildKey("home", "members", "h1")).thenReturn("key");
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(homeMemberRepository.selectList(any())).thenReturn(List.of(member("u1", 1), member("u2", 3)));

        cacheManager.reloadHomeMembersCache("h1");

        verify(redisUtils).delete("key");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Integer>> captor = ArgumentCaptor.forClass(Map.class);
        verify(hashOperations).putAll(eq("key"), captor.capture());
        assertEquals(1, captor.getValue().get("u1"));
        assertEquals(3, captor.getValue().get("u2"));
        verify(redisTemplate).expire("key", 7, TimeUnit.DAYS);
    }

    @Test
    void reloadHomeMembersCache_emptyMembers_onlyDeletes() {
        when(redisUtils.buildKey("home", "members", "h1")).thenReturn("key");
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(homeMemberRepository.selectList(any())).thenReturn(Collections.emptyList());

        cacheManager.reloadHomeMembersCache("h1");

        verify(redisUtils).delete("key");
        verify(hashOperations, never()).putAll(anyString(), any());
    }

    @Test
    void getUserRole_cacheHit_returnsRoleWithoutReload() {
        when(redisUtils.buildKey("home", "members", "h1")).thenReturn("key");
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(hashOperations.get("key", "u1")).thenReturn(2);

        assertEquals(2, cacheManager.getUserRole("h1", "u1"));
        verify(homeMemberRepository, never()).selectList(any());
    }

    @Test
    void getUserRole_cacheMiss_reloadsAndReturnsRole() {
        when(redisUtils.buildKey("home", "members", "h1")).thenReturn("key");
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(hashOperations.get("key", "u1")).thenReturn(null, 3);
        when(homeMemberRepository.selectList(any())).thenReturn(List.of(member("u1", 3)));

        assertEquals(3, cacheManager.getUserRole("h1", "u1"));
        verify(redisUtils).delete("key");
    }

    @Test
    void getUserRole_cacheMissAndNoDbRow_returnsNull() {
        when(redisUtils.buildKey("home", "members", "h1")).thenReturn("key");
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(hashOperations.get("key", "u1")).thenReturn(null);
        when(homeMemberRepository.selectList(any())).thenReturn(Collections.emptyList());

        assertNull(cacheManager.getUserRole("h1", "u1"));
    }

    @Test
    void updateUserRoleCache_putsSingleEntry() {
        when(redisUtils.buildKey("home", "members", "h1")).thenReturn("key");
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);

        cacheManager.updateUserRoleCache("h1", "u1", 2);

        verify(hashOperations).put("key", "u1", 2);
    }

    @Test
    void removeUserRoleCache_deletesSingleEntry() {
        when(redisUtils.buildKey("home", "members", "h1")).thenReturn("key");
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);

        cacheManager.removeUserRoleCache("h1", "u1");

        verify(hashOperations).delete("key", "u1");
    }

    @Test
    void removeHomeMembersCache_deletesKey() {
        when(redisUtils.buildKey("home", "members", "h1")).thenReturn("key");

        cacheManager.removeHomeMembersCache("h1");

        verify(redisUtils).delete("key");
    }
}

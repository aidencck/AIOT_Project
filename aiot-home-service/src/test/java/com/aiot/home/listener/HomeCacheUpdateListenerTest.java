package com.aiot.home.listener;

import com.aiot.home.event.HomeCacheOp;
import com.aiot.home.event.HomeCacheUpdateEvent;
import com.aiot.home.service.HomeCacheManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

/**
 * 家庭缓存更新监听器：按事件操作类型分派到对应缓存维护方法。
 */
@ExtendWith(MockitoExtension.class)
class HomeCacheUpdateListenerTest {

    @Mock
    private HomeCacheManager cacheManager;

    @Test
    void onCacheUpdate_updateUserRole() {
        HomeCacheUpdateListener listener = new HomeCacheUpdateListener(cacheManager);

        listener.onCacheUpdate(new HomeCacheUpdateEvent(HomeCacheOp.UPDATE_USER_ROLE, "h1", "u1", 2));

        verify(cacheManager).updateUserRoleCache("h1", "u1", 2);
        verifyNoMoreInteractions(cacheManager);
    }

    @Test
    void onCacheUpdate_removeUserRole() {
        HomeCacheUpdateListener listener = new HomeCacheUpdateListener(cacheManager);

        listener.onCacheUpdate(new HomeCacheUpdateEvent(HomeCacheOp.REMOVE_USER_ROLE, "h1", "u1", null));

        verify(cacheManager).removeUserRoleCache("h1", "u1");
        verifyNoMoreInteractions(cacheManager);
    }

    @Test
    void onCacheUpdate_removeHomeMembers() {
        HomeCacheUpdateListener listener = new HomeCacheUpdateListener(cacheManager);

        listener.onCacheUpdate(new HomeCacheUpdateEvent(HomeCacheOp.REMOVE_HOME_MEMBERS, "h1", null, null));

        verify(cacheManager).removeHomeMembersCache("h1");
        verifyNoMoreInteractions(cacheManager);
    }
}

package com.aiot.home.utils;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 用户上下文（ThreadLocal）读写与 globalUserId 回落分支。
 */
class UserContextTest {

    @AfterEach
    void tearDown() {
        UserContext.remove();
    }

    @Test
    void get_returnsNullWhenUnset() {
        UserContext.remove();
        assertNull(UserContext.get());
    }

    @Test
    void setAndGet_roundTrip() {
        UserContext.set(new UserContext.UserInfo("u1", "gu1", "13800138000"));

        UserContext.UserInfo info = UserContext.get();
        assertEquals("u1", info.getUserId());
        assertEquals("gu1", info.getGlobalUserId());
        assertEquals("13800138000", info.getPhone());
    }

    @Test
    void setNull_removesContext() {
        UserContext.set(new UserContext.UserInfo("u1", "gu1", "13800138000"));
        UserContext.set(null);

        assertNull(UserContext.get());
    }

    @Test
    void remove_clearsContext() {
        UserContext.set(new UserContext.UserInfo("u1", "gu1", "13800138000"));
        UserContext.remove();

        assertNull(UserContext.get());
    }

    @Test
    void userInfo_twoArgConstructor_defaultsGlobalUserIdToUserId() {
        UserContext.UserInfo info = new UserContext.UserInfo("u1", "13800138000");

        assertEquals("u1", info.getUserId());
        assertEquals("u1", info.getGlobalUserId());
    }

    @Test
    void userInfo_blankGlobalUserId_fallsBackToUserId() {
        UserContext.UserInfo info = new UserContext.UserInfo("u1", "  ", "13800138000");

        assertEquals("u1", info.getGlobalUserId());
    }

    @Test
    void userInfo_presentGlobalUserId_returnsIt() {
        UserContext.UserInfo info = new UserContext.UserInfo("u1", "gu1", "13800138000");

        assertEquals("gu1", info.getGlobalUserId());
    }
}

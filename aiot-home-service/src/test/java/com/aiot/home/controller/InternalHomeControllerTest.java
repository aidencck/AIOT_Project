package com.aiot.home.controller;

import com.aiot.common.api.Result;
import com.aiot.common.dto.home.HomeRoomRelationCheckResp;
import com.aiot.home.service.HomeCacheManager;
import com.aiot.home.service.HomeService;
import com.aiot.home.service.RoomService;
import com.aiot.home.utils.UserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * InternalHomeController 内部接口：家庭权限校验（未登录/空角色/满足/不满足）与家庭-房间关系校验。
 */
@ExtendWith(MockitoExtension.class)
class InternalHomeControllerTest {

    @Mock
    private HomeCacheManager homeCacheManager;

    @Mock
    private HomeService homeService;

    @Mock
    private RoomService roomService;

    private InternalHomeController controller;

    @BeforeEach
    void setUp() {
        controller = new InternalHomeController();
        ReflectionTestUtils.setField(controller, "homeCacheManager", homeCacheManager);
        ReflectionTestUtils.setField(controller, "homeService", homeService);
        ReflectionTestUtils.setField(controller, "roomService", roomService);
    }

    @AfterEach
    void tearDown() {
        UserContext.remove();
    }

    @Test
    void checkHomePermission_falseWhenNotLoggedIn() {
        UserContext.remove();

        Result<Boolean> result = controller.checkHomePermission("h1", 3);

        assertFalse(result.getData());
    }

    @Test
    void checkHomePermission_falseWhenUserIdBlank() {
        UserContext.set(new UserContext.UserInfo("  ", "  ", "13800138000"));

        assertFalse(controller.checkHomePermission("h1", 3).getData());
    }

    @Test
    void checkHomePermission_falseWhenRoleMissing() {
        UserContext.set(new UserContext.UserInfo("user-1", "user-1", "13800138000"));
        when(homeCacheManager.getUserRole("h1", "user-1")).thenReturn(null);

        assertFalse(controller.checkHomePermission("h1", 3).getData());
    }

    @Test
    void checkHomePermission_trueWhenRoleWithinMin() {
        UserContext.set(new UserContext.UserInfo("user-1", "user-1", "13800138000"));
        when(homeCacheManager.getUserRole("h1", "user-1")).thenReturn(2);

        assertTrue(controller.checkHomePermission("h1", 3).getData());
    }

    @Test
    void checkHomePermission_falseWhenRoleExceedsMin() {
        UserContext.set(new UserContext.UserInfo("user-1", "user-1", "13800138000"));
        when(homeCacheManager.getUserRole("h1", "user-1")).thenReturn(3);

        assertFalse(controller.checkHomePermission("h1", 2).getData());
    }

    @Test
    void checkHomeRoomRelation_withoutRoomId_marksRoomPresenceTrue() {
        when(homeService.existsHome("h1")).thenReturn(true);

        Result<HomeRoomRelationCheckResp> result = controller.checkHomeRoomRelation("h1", null);

        assertTrue(result.getData().getHomeExists());
        assertTrue(result.getData().getRoomExists());
        assertTrue(result.getData().getRoomBelongsToHome());
    }

    @Test
    void checkHomeRoomRelation_withBlankRoomId_marksRoomPresenceTrue() {
        when(homeService.existsHome("h1")).thenReturn(true);

        Result<HomeRoomRelationCheckResp> result = controller.checkHomeRoomRelation("h1", "  ");

        assertTrue(result.getData().getRoomExists());
        assertTrue(result.getData().getRoomBelongsToHome());
    }

    @Test
    void checkHomeRoomRelation_withRoomId_resolvesRoomState() {
        when(homeService.existsHome("h1")).thenReturn(true);
        when(roomService.existsRoom("r1")).thenReturn(true);
        when(roomService.roomBelongsToHome("r1", "h1")).thenReturn(false);

        Result<HomeRoomRelationCheckResp> result = controller.checkHomeRoomRelation("h1", "r1");

        assertTrue(result.getData().getHomeExists());
        assertTrue(result.getData().getRoomExists());
        assertFalse(result.getData().getRoomBelongsToHome());
    }

    @Test
    void checkHomeRoomRelation_homeMissing() {
        when(homeService.existsHome("h1")).thenReturn(false);

        assertEquals(false, controller.checkHomeRoomRelation("h1", null).getData().getHomeExists());
    }
}

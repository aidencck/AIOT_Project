package com.aiot.home.controller;

import com.aiot.home.dto.HomeCreateReq;
import com.aiot.home.dto.HomeMemberAddReq;
import com.aiot.home.dto.HomeMemberResp;
import com.aiot.home.dto.HomeMemberRoleUpdateReq;
import com.aiot.home.dto.HomeResp;
import com.aiot.home.dto.HomeUpdateReq;
import com.aiot.home.service.HomeCacheManager;
import com.aiot.home.service.HomeService;
import com.aiot.home.utils.UserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * HomeController 委派行为：从用户上下文提取 userId 并转发到 HomeService/HomeCacheManager。
 */
@ExtendWith(MockitoExtension.class)
class HomeControllerTest {

    @Mock
    private HomeService homeService;

    @Mock
    private HomeCacheManager homeCacheManager;

    private HomeController controller;

    @BeforeEach
    void setUp() {
        controller = new HomeController();
        ReflectionTestUtils.setField(controller, "homeService", homeService);
        ReflectionTestUtils.setField(controller, "homeCacheManager", homeCacheManager);
        UserContext.set(new UserContext.UserInfo("user-1", "user-1", "13800138000"));
    }

    @AfterEach
    void tearDown() {
        UserContext.remove();
    }

    @Test
    void createHome_delegatesWithCurrentUser() {
        HomeCreateReq req = new HomeCreateReq();
        req.setName("我的家");
        when(homeService.createHome(req, "user-1")).thenReturn("h1");

        assertEquals("h1", controller.createHome(req));
        verify(homeService).createHome(req, "user-1");
    }

    @Test
    void listMyHomes_delegatesWithCurrentUser() {
        HomeResp resp = new HomeResp();
        resp.setId("h1");
        when(homeService.listUserHomes("user-1")).thenReturn(List.of(resp));

        assertEquals(1, controller.listMyHomes().size());
    }

    @Test
    void getHomeDetail_delegatesWithCurrentUser() {
        HomeResp resp = new HomeResp();
        resp.setId("h1");
        when(homeService.getHomeDetail("h1", "user-1")).thenReturn(resp);

        assertEquals("h1", controller.getHomeDetail("h1").getId());
    }

    @Test
    void deleteHome_delegatesWithCurrentUser() {
        controller.deleteHome("h1");
        verify(homeService).deleteHome("h1", "user-1");
    }

    @Test
    void listHomeMembers_delegates() {
        HomeMemberResp m = new HomeMemberResp();
        m.setUserId("u2");
        when(homeService.listHomeMembers("h1")).thenReturn(List.of(m));

        assertEquals(1, controller.listHomeMembers("h1").size());
    }

    @Test
    void updateHome_delegatesWithCurrentUser() {
        HomeUpdateReq req = new HomeUpdateReq();
        req.setName("新家");

        controller.updateHome("h1", req);

        verify(homeService).updateHome("h1", req, "user-1");
    }

    @Test
    void addHomeMember_delegatesWithCurrentUser() {
        HomeMemberAddReq req = new HomeMemberAddReq();
        req.setUserId("u2");
        req.setRole(3);

        controller.addHomeMember("h1", req);

        verify(homeService).addHomeMember("h1", req, "user-1");
    }

    @Test
    void updateHomeMemberRole_delegatesWithOperator() {
        HomeMemberRoleUpdateReq req = new HomeMemberRoleUpdateReq();
        req.setRole(2);

        controller.updateHomeMemberRole("h1", "u2", req);

        verify(homeService).updateHomeMemberRole("h1", "u2", req, "user-1");
    }

    @Test
    void removeHomeMember_delegatesWithOperator() {
        controller.removeHomeMember("h1", "u2");
        verify(homeService).removeHomeMember("h1", "u2", "user-1");
    }

    @Test
    void checkHomePermission_trueWhenRoleWithinMin() {
        when(homeCacheManager.getUserRole("h1", "user-1")).thenReturn(2);
        assertTrue(controller.checkHomePermission("h1", 3));
    }

    @Test
    void checkHomePermission_falseWhenRoleNull() {
        when(homeCacheManager.getUserRole("h1", "user-1")).thenReturn(null);
        assertFalse(controller.checkHomePermission("h1", 3));
    }

    @Test
    void checkHomePermission_falseWhenRoleExceedsMin() {
        when(homeCacheManager.getUserRole("h1", "user-1")).thenReturn(3);
        assertFalse(controller.checkHomePermission("h1", 2));
    }
}

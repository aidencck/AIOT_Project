package com.aiot.home.controller;

import com.aiot.home.dto.RoomCreateReq;
import com.aiot.home.dto.RoomResp;
import com.aiot.home.dto.RoomUpdateReq;
import com.aiot.home.service.RoomService;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * RoomController 委派行为：从用户上下文提取 userId 并转发到 RoomService。
 */
@ExtendWith(MockitoExtension.class)
class RoomControllerTest {

    @Mock
    private RoomService roomService;

    private RoomController controller;

    @BeforeEach
    void setUp() {
        controller = new RoomController();
        ReflectionTestUtils.setField(controller, "roomService", roomService);
        UserContext.set(new UserContext.UserInfo("user-1", "user-1", "13800138000"));
    }

    @AfterEach
    void tearDown() {
        UserContext.remove();
    }

    @Test
    void createRoom_delegatesWithCurrentUser() {
        RoomCreateReq req = new RoomCreateReq();
        req.setHomeId("h1");
        req.setName("客厅");
        when(roomService.createRoom(req, "user-1")).thenReturn("r1");

        assertEquals("r1", controller.createRoom(req));
    }

    @Test
    void listRooms_delegatesWithCurrentUser() {
        RoomResp resp = new RoomResp();
        resp.setId("r1");
        when(roomService.listRoomsByHomeId("h1", "user-1")).thenReturn(List.of(resp));

        assertEquals(1, controller.listRooms("h1").size());
    }

    @Test
    void updateRoom_delegatesWithCurrentUser() {
        RoomUpdateReq req = new RoomUpdateReq();
        req.setName("客厅");

        controller.updateRoom("r1", "h1", req);

        verify(roomService).updateRoom("r1", "h1", req, "user-1");
    }

    @Test
    void deleteRoom_delegatesWithCurrentUser() {
        controller.deleteRoom("r1", "h1");

        verify(roomService).deleteRoom("r1", "h1", "user-1");
    }
}

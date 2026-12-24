package com.aiot.home.service.impl;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.home.dto.RoomCreateReq;
import com.aiot.home.dto.RoomResp;
import com.aiot.home.dto.RoomUpdateReq;
import com.aiot.home.entity.Room;
import com.aiot.home.event.HomeDeleteCompensationEvent;
import com.aiot.home.repository.RoomRepository;
import com.aiot.home.service.HomeDeleteCompensationTaskService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * RoomServiceImpl 其余分支：创建、列表、删除成功、存在性/归属校验、按家庭批量删除。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RoomServiceImplExtraTest {

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private HomeDeleteCompensationTaskService homeDeleteCompensationTaskService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private RoomServiceImpl roomService;

    private static Room room(String id, String homeId, String name) {
        Room r = new Room();
        r.setId(id);
        r.setHomeId(homeId);
        r.setName(name);
        return r;
    }

    @Test
    void createRoom_returnsGeneratedId() {
        when(roomRepository.insert(any(Room.class))).thenAnswer(inv -> {
            ((Room) inv.getArgument(0)).setId("room-new");
            return 1;
        });

        RoomCreateReq req = new RoomCreateReq();
        req.setHomeId("h1");
        req.setName("客厅");

        assertEquals("room-new", roomService.createRoom(req, "user-1"));
        ArgumentCaptor<Room> captor = ArgumentCaptor.forClass(Room.class);
        verify(roomRepository).insert(captor.capture());
        assertEquals("h1", captor.getValue().getHomeId());
        assertEquals("客厅", captor.getValue().getName());
    }

    @Test
    void listRoomsByHomeId_mapsRooms() {
        when(roomRepository.selectList(any())).thenReturn(List.of(room("r1", "h1", "客厅"), room("r2", "h1", "卧室")));

        List<RoomResp> rooms = roomService.listRoomsByHomeId("h1", "user-1");

        assertEquals(2, rooms.size());
        assertEquals("r1", rooms.get(0).getId());
        assertEquals("h1", rooms.get(0).getHomeId());
        assertEquals("客厅", rooms.get(0).getName());
    }

    @Test
    void listRoomsByHomeId_emptyReturnsEmptyList() {
        when(roomRepository.selectList(any())).thenReturn(Collections.emptyList());

        assertTrue(roomService.listRoomsByHomeId("h1", "user-1").isEmpty());
    }

    @Test
    void deleteRoom_success_publishesCompensation() {
        when(roomRepository.selectById("r1")).thenReturn(room("r1", "h1", "客厅"));
        when(homeDeleteCompensationTaskService.createPendingRoomTask("r1", "h1")).thenReturn("task-1");

        roomService.deleteRoom("r1", "h1", "user-1");

        verify(roomRepository).deleteById("r1");
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(captor.capture());
        assertEquals("task-1", ((HomeDeleteCompensationEvent) captor.getValue()).taskId());
    }

    @Test
    void deleteRoom_rejectsWhenRoomMissing() {
        when(roomRepository.selectById("r1")).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> roomService.deleteRoom("r1", "h1", "user-1"));
        assertEquals(ResultCode.ROOM_NOT_FOUND, ex.getResultCode());
    }

    @Test
    void updateRoom_rejectsWhenRoomMissing() {
        when(roomRepository.selectById("r1")).thenReturn(null);

        RoomUpdateReq req = new RoomUpdateReq();
        req.setName("客厅");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> roomService.updateRoom("r1", "h1", req, "user-1"));
        assertEquals(ResultCode.ROOM_NOT_FOUND, ex.getResultCode());
    }

    @Test
    void updateRoom_whenRoomTypeNull_keepsExistingType() {
        Room existing = room("r1", "h1", "old");
        existing.setRoomType("卧室");
        when(roomRepository.selectById("r1")).thenReturn(existing);

        RoomUpdateReq req = new RoomUpdateReq();
        req.setName("客厅");

        roomService.updateRoom("r1", "h1", req, "user-1");

        assertEquals("客厅", existing.getName());
        assertEquals("卧室", existing.getRoomType());
        verify(roomRepository).updateById(existing);
    }

    @Test
    void existsRoom_trueWhenPresent() {
        when(roomRepository.selectById("r1")).thenReturn(room("r1", "h1", "客厅"));
        assertTrue(roomService.existsRoom("r1"));
    }

    @Test
    void existsRoom_falseWhenAbsent() {
        when(roomRepository.selectById("r1")).thenReturn(null);
        assertFalse(roomService.existsRoom("r1"));
    }

    @Test
    void roomBelongsToHome_trueWhenMatches() {
        when(roomRepository.selectById("r1")).thenReturn(room("r1", "h1", "客厅"));
        assertTrue(roomService.roomBelongsToHome("r1", "h1"));
    }

    @Test
    void roomBelongsToHome_falseWhenDifferentHome() {
        when(roomRepository.selectById("r1")).thenReturn(room("r1", "h2", "客厅"));
        assertFalse(roomService.roomBelongsToHome("r1", "h1"));
    }

    @Test
    void roomBelongsToHome_falseWhenRoomMissing() {
        when(roomRepository.selectById("r1")).thenReturn(null);
        assertFalse(roomService.roomBelongsToHome("r1", "h1"));
    }

    @Test
    void roomBelongsToHome_falseWhenRoomHomeIdNull() {
        when(roomRepository.selectById("r1")).thenReturn(room("r1", null, "客厅"));
        assertFalse(roomService.roomBelongsToHome("r1", "h1"));
    }

    @Test
    void deleteRoomsByHomeId_returnsDeletedCount() {
        when(roomRepository.delete(any())).thenReturn(3);

        assertEquals(3, roomService.deleteRoomsByHomeId("h1"));
    }

    @Test
    void createRoom_doesNotPublishEvent() {
        when(roomRepository.insert(any(Room.class))).thenReturn(1);

        RoomCreateReq req = new RoomCreateReq();
        req.setHomeId("h1");
        req.setName("客厅");

        roomService.createRoom(req, "user-1");

        verify(eventPublisher, never()).publishEvent(any());
    }
}

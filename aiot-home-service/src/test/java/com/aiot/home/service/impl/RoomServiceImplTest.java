package com.aiot.home.service.impl;

import com.aiot.common.api.ResultCode;
import com.aiot.common.exception.BusinessException;
import com.aiot.home.dto.RoomUpdateReq;
import com.aiot.home.entity.Room;
import com.aiot.home.repository.RoomRepository;
import com.aiot.home.service.HomeDeleteCompensationTaskService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 房间资源归属（homeId）二次校验回归测试。
 * 覆盖：同 home 访问放行 / 跨 home 伪造 homeId 越权拒绝。
 */
@ExtendWith(MockitoExtension.class)
class RoomServiceImplTest {

    @Mock
    private RoomRepository roomRepository;

    @Mock
    private HomeDeleteCompensationTaskService homeDeleteCompensationTaskService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private RoomServiceImpl roomService;

    @Test
    void updateRoom_shouldAllowWhenRoomBelongsToRequestedHome() {
        Room room = new Room();
        room.setId("room-1");
        room.setHomeId("home-1");
        when(roomRepository.selectById("room-1")).thenReturn(room);

        RoomUpdateReq req = new RoomUpdateReq();
        req.setName("客厅");
        req.setRoomType("客厅");

        // 同一 home 下的资源访问：通过
        roomService.updateRoom("room-1", "home-1", req, "user-1");

        assertEquals("客厅", room.getName());
        assertEquals("客厅", room.getRoomType());
        verify(roomRepository).updateById(room);
    }

    @Test
    void updateRoom_shouldRejectWhenRoomBelongsToAnotherHome() {
        Room room = new Room();
        room.setId("room-1");
        room.setHomeId("home-1");
        when(roomRepository.selectById("room-1")).thenReturn(room);

        RoomUpdateReq req = new RoomUpdateReq();
        req.setName("客厅");

        // 伪造他人 homeId 越权更新：必须拒绝
        BusinessException ex = assertThrows(BusinessException.class,
                () -> roomService.updateRoom("room-1", "home-2", req, "user-1"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
        verify(roomRepository, never()).updateById(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void deleteRoom_shouldRejectWhenRoomBelongsToAnotherHome() {
        Room room = new Room();
        room.setId("room-1");
        room.setHomeId("home-1");
        when(roomRepository.selectById("room-1")).thenReturn(room);

        // 伪造他人 homeId 越权删除：必须拒绝，且不得触发删除或补偿任务
        BusinessException ex = assertThrows(BusinessException.class,
                () -> roomService.deleteRoom("room-1", "home-2", "user-1"));
        assertEquals(ResultCode.FORBIDDEN, ex.getResultCode());
        verify(roomRepository, never()).deleteById("room-1");
        verifyNoInteractions(homeDeleteCompensationTaskService);
        verifyNoInteractions(eventPublisher);
    }
}

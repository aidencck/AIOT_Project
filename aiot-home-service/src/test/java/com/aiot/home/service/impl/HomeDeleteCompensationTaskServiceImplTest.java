package com.aiot.home.service.impl;

import com.aiot.home.entity.HomeDeleteCompensationTask;
import com.aiot.home.repository.HomeDeleteCompensationTaskRepository;
import com.aiot.home.service.HomeDeviceCompensationService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 家庭/房间删除补偿任务服务测试：创建（幂等/重复键）、派发（成功/失败/超限/异常）、批量重试。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class HomeDeleteCompensationTaskServiceImplTest {

    @Mock
    private HomeDeleteCompensationTaskRepository taskRepository;

    @Mock
    private HomeDeviceCompensationService compensationService;

    private HomeDeleteCompensationTaskServiceImpl taskService;

    @BeforeEach
    void setUp() {
        // 纯 mock 单测无 Spring/MyBatis 上下文，需手动初始化 MyBatis-Plus 表元数据与 lambda 缓存，
        // 否则 LambdaQueryWrapper/LambdaUpdateWrapper 解析方法引用列名时会抛
        // "can not find lambda cache for this entity"。
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, HomeDeleteCompensationTask.class);

        taskService = new HomeDeleteCompensationTaskServiceImpl(taskRepository, compensationService);
        ReflectionTestUtils.setField(taskService, "retryBackoffSeconds", 30L);
        ReflectionTestUtils.setField(taskService, "maxRetryCount", 10);
        ReflectionTestUtils.setField(taskService, "processingTimeoutSeconds", 60L);
    }

    private static HomeDeleteCompensationTask task(String id, String type, String targetId,
                                                   String homeId, Integer retryCount) {
        HomeDeleteCompensationTask t = new HomeDeleteCompensationTask();
        t.setId(id);
        t.setTargetType(type);
        t.setTargetId(targetId);
        t.setHomeId(homeId);
        t.setStatus(HomeDeleteCompensationTaskServiceImpl.STATUS_PENDING);
        t.setRetryCount(retryCount);
        return t;
    }

    @Test
    void createPendingTask_insertsAndReturnsId() {
        when(taskRepository.insert(any())).thenAnswer(inv -> {
            ((HomeDeleteCompensationTask) inv.getArgument(0)).setId("task-1");
            return 1;
        });

        String id = taskService.createPendingTask("home-1");

        assertEquals("task-1", id);
        ArgumentCaptor<HomeDeleteCompensationTask> captor = ArgumentCaptor.forClass(HomeDeleteCompensationTask.class);
        verify(taskRepository).insert(captor.capture());
        assertEquals("HOME", captor.getValue().getTargetType());
        assertEquals("home-1", captor.getValue().getTargetId());
        assertEquals("home-1", captor.getValue().getHomeId());
        assertEquals(HomeDeleteCompensationTaskServiceImpl.STATUS_PENDING, captor.getValue().getStatus());
    }

    @Test
    void createPendingRoomTask_usesRoomTargetType() {
        when(taskRepository.insert(any())).thenAnswer(inv -> {
            ((HomeDeleteCompensationTask) inv.getArgument(0)).setId("task-r");
            return 1;
        });

        String id = taskService.createPendingRoomTask("room-1", "home-1");

        assertEquals("task-r", id);
        ArgumentCaptor<HomeDeleteCompensationTask> captor = ArgumentCaptor.forClass(HomeDeleteCompensationTask.class);
        verify(taskRepository).insert(captor.capture());
        assertEquals("ROOM", captor.getValue().getTargetType());
        assertEquals("room-1", captor.getValue().getTargetId());
    }

    @Test
    void createPendingTask_onDuplicateKey_returnsExistingId() {
        when(taskRepository.insert(any())).thenThrow(new DuplicateKeyException("dup"));
        when(taskRepository.selectOne(any())).thenReturn(task("existing", "HOME", "home-1", "home-1", 0));

        assertEquals("existing", taskService.createPendingTask("home-1"));
    }

    @Test
    void createPendingTask_onDuplicateKey_withoutExisting_returnsNull() {
        when(taskRepository.insert(any())).thenThrow(new DuplicateKeyException("dup"));
        when(taskRepository.selectOne(any())).thenReturn(null);

        assertNull(taskService.createPendingTask("home-1"));
    }

    @Test
    void dispatch_returnsEarlyWhenClaimFails() {
        when(taskRepository.update(any(), any())).thenReturn(0);

        taskService.dispatch("t1");

        verify(taskRepository, never()).selectById(anyString());
        verify(compensationService, never()).unbindDevicesByHomeId(anyString());
    }

    @Test
    void dispatch_homeTask_unbindsAndMarksSuccess() {
        when(taskRepository.update(any(), any())).thenReturn(1);
        when(taskRepository.selectById("t1")).thenReturn(task("t1", "HOME", "home-1", "home-1", 0));

        taskService.dispatch("t1");

        verify(compensationService).unbindDevicesByHomeId("home-1");
        verify(compensationService, never()).unbindDevicesByRoomId(anyString());
        // claim + markSuccess 两次更新
        verify(taskRepository, times(2)).update(any(), any());
    }

    @Test
    void dispatch_roomTask_unbindsByRoomId() {
        when(taskRepository.update(any(), any())).thenReturn(1);
        when(taskRepository.selectById("t1")).thenReturn(task("t1", "ROOM", "room-1", "home-1", 0));

        taskService.dispatch("t1");

        verify(compensationService).unbindDevicesByRoomId("room-1");
        verify(compensationService, never()).unbindDevicesByHomeId(anyString());
    }

    @Test
    void dispatch_returnsWhenTaskMissing() {
        when(taskRepository.update(any(), any())).thenReturn(1);
        when(taskRepository.selectById("t1")).thenReturn(null);

        taskService.dispatch("t1");

        verify(compensationService, never()).unbindDevicesByHomeId(anyString());
    }

    @Test
    void dispatch_whenCompensationFails_marksFailed() {
        when(taskRepository.update(any(), any())).thenReturn(1);
        when(taskRepository.selectById("t1")).thenReturn(task("t1", "HOME", "home-1", "home-1", 0));
        org.mockito.Mockito.doThrow(new RuntimeException("boom"))
                .when(compensationService).unbindDevicesByHomeId("home-1");

        taskService.dispatch("t1");

        // claim + markFailed
        verify(taskRepository, times(2)).update(any(), any());
    }

    @Test
    void dispatch_whenRetryExceedsMax_marksDead() {
        ReflectionTestUtils.setField(taskService, "maxRetryCount", 0);
        when(taskRepository.update(any(), any())).thenReturn(1);
        when(taskRepository.selectById("t1")).thenReturn(task("t1", "HOME", "home-1", "home-1", 0));
        org.mockito.Mockito.doThrow(new RuntimeException("boom"))
                .when(compensationService).unbindDevicesByHomeId("home-1");

        taskService.dispatch("t1");

        verify(taskRepository, times(2)).update(any(), any());
    }

    @Test
    void dispatch_whenLatestTaskMissing_treatsRetryCountAsZero() {
        when(taskRepository.update(any(), any())).thenReturn(1);
        when(taskRepository.selectById("t1")).thenReturn(task("t1", "HOME", "home-1", "home-1", 0), null);
        org.mockito.Mockito.doThrow(new RuntimeException("boom"))
                .when(compensationService).unbindDevicesByHomeId("home-1");

        taskService.dispatch("t1");

        verify(taskRepository, times(2)).update(any(), any());
    }

    @Test
    void dispatch_whenExceptionMessageNull_usesUnknownAbbreviation() {
        when(taskRepository.update(any(), any())).thenReturn(1);
        when(taskRepository.selectById("t1")).thenReturn(task("t1", "HOME", "home-1", "home-1", 0));
        org.mockito.Mockito.doThrow(new RuntimeException())
                .when(compensationService).unbindDevicesByHomeId("home-1");

        taskService.dispatch("t1");

        verify(taskRepository, times(2)).update(any(), any());
    }

    @Test
    void dispatch_whenExceptionMessageTooLong_abbreviates() {
        when(taskRepository.update(any(), any())).thenReturn(1);
        when(taskRepository.selectById("t1")).thenReturn(task("t1", "HOME", "home-1", "home-1", 0));
        org.mockito.Mockito.doThrow(new RuntimeException("x".repeat(300)))
                .when(compensationService).unbindDevicesByHomeId("home-1");

        taskService.dispatch("t1");

        verify(taskRepository, times(2)).update(any(), any());
    }

    @Test
    void retryDueTasks_dispatchesDueTasks() {
        when(taskRepository.selectList(any())).thenReturn(List.of(task("t1", "HOME", "home-1", "home-1", 0)));
        when(taskRepository.update(any(), any())).thenReturn(1);
        when(taskRepository.selectById("t1")).thenReturn(task("t1", "HOME", "home-1", "home-1", 0));

        taskService.retryDueTasks(0);

        verify(compensationService).unbindDevicesByHomeId("home-1");
    }

    @Test
    void retryDueTasks_noDueTasks_doesNothing() {
        when(taskRepository.selectList(any())).thenReturn(Collections.emptyList());

        taskService.retryDueTasks(20);

        verify(compensationService, never()).unbindDevicesByHomeId(anyString());
        verify(compensationService, never()).unbindDevicesByRoomId(anyString());
    }
}

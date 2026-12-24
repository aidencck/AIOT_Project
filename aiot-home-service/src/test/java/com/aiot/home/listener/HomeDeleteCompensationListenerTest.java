package com.aiot.home.listener;

import com.aiot.home.event.HomeDeleteCompensationEvent;
import com.aiot.home.service.HomeDeleteCompensationTaskService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

/**
 * 家庭删除补偿监听器：事务提交后派发补偿任务。
 */
@ExtendWith(MockitoExtension.class)
class HomeDeleteCompensationListenerTest {

    @Mock
    private HomeDeleteCompensationTaskService taskService;

    @Test
    void onHomeDeleted_dispatchesTask() {
        HomeDeleteCompensationListener listener = new HomeDeleteCompensationListener(taskService);

        listener.onHomeDeleted(new HomeDeleteCompensationEvent("task-1"));

        verify(taskService).dispatch("task-1");
    }
}

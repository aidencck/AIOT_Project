package com.aiot.home.job;

import com.aiot.home.service.HomeDeleteCompensationTaskService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.mockito.Mockito.verify;

/**
 * 家庭删除补偿重试定时任务：按配置批量触发到期任务重试。
 */
@ExtendWith(MockitoExtension.class)
class HomeDeleteCompensationRetryJobTest {

    @Mock
    private HomeDeleteCompensationTaskService taskService;

    @Test
    void retry_delegatesToServiceWithConfiguredBatchSize() {
        HomeDeleteCompensationRetryJob job = new HomeDeleteCompensationRetryJob(taskService);
        ReflectionTestUtils.setField(job, "batchSize", 25);

        job.retry();

        verify(taskService).retryDueTasks(25);
    }
}

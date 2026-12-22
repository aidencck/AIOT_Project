package com.aiot.common.concurrent;

import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;

import java.util.Map;

/**
 * MDC 上下文透传装饰器。
 *
 * <p>把提交任务线程的 MDC（含 {@code traceId}）复制到工作线程，任务执行完毕后恢复工作线程原上下文，
 * 避免 {@code @Async} / {@code ThreadPoolTaskExecutor} / {@code CompletableFuture} 场景下 traceId 跨线程丢失。</p>
 *
 * <p>Implements [.cursorrules §6 · traceId 跨线程不丢]</p>
 */
public class MdcTaskDecorator implements TaskDecorator {

    @Override
    public Runnable decorate(Runnable runnable) {
        Map<String, String> callerContext = MDC.getCopyOfContextMap();
        return () -> {
            Map<String, String> previous = MDC.getCopyOfContextMap();
            try {
                if (callerContext == null) {
                    MDC.clear();
                } else {
                    MDC.setContextMap(callerContext);
                }
                runnable.run();
            } finally {
                if (previous == null) {
                    MDC.clear();
                } else {
                    MDC.setContextMap(previous);
                }
            }
        };
    }
}

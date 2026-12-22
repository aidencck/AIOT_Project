package com.aiot.common.concurrent;

import com.aiot.common.http.TracePropagation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link MdcTaskDecorator} 单元测试。
 *
 * <p>Implements [.cursorrules §6 · traceId 跨线程不丢]：验证提交线程的 MDC（traceId）
 * 在工作线程内可见，且任务结束后工作线程上下文被还原，不污染池化线程。</p>
 */
class MdcTaskDecoratorTest {

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void shouldPropagateTraceIdToWorkerThread() throws Exception {
        MDC.put(TracePropagation.MDC_TRACE_ID_KEY, "trace-decorated");
        MdcTaskDecorator decorator = new MdcTaskDecorator();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<String> observed = new AtomicReference<>();
        try {
            pool.submit(decorator.decorate(() -> observed.set(TracePropagation.currentTraceId()))).get();
        } finally {
            pool.shutdownNow();
        }

        assertEquals("trace-decorated", observed.get());
    }

    @Test
    void shouldRestoreWorkerContextAfterTask() throws Exception {
        MDC.put(TracePropagation.MDC_TRACE_ID_KEY, "trace-caller");
        MdcTaskDecorator decorator = new MdcTaskDecorator();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<String> secondRun = new AtomicReference<>();
        try {
            pool.submit(decorator.decorate(() -> { /* first run keeps caller ctx */ })).get();
            // 提交线程已清除 MDC，第二次任务在工作线程残留时应读到 null（证明已还原）
            MDC.clear();
            pool.submit(decorator.decorate(() -> secondRun.set(TracePropagation.currentTraceId()))).get();
        } finally {
            pool.shutdownNow();
        }

        assertNull(secondRun.get());
    }

    @Test
    void shouldNotLeakContextWhenCallerHasNoMdc() throws Exception {
        MdcTaskDecorator decorator = new MdcTaskDecorator();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<String> observed = new AtomicReference<>("sentinel");
        try {
            // 先制造工作线程上的脏上下文，再确认无调用方 MDC 时被清空
            MDC.put(TracePropagation.MDC_TRACE_ID_KEY, "dirty");
            pool.submit(decorator.decorate(() -> { })).get();
            MDC.clear();
            pool.submit(decorator.decorate(() -> observed.set(TracePropagation.currentTraceId()))).get();
        } finally {
            pool.shutdownNow();
        }

        assertNull(observed.get());
    }
}

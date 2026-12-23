package com.aiot.device.service;

import com.aiot.device.repository.DeviceRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DeviceStatusBufferServiceTest {

    private static final String STREAM = "aiot:stream:device-event";
    private static final String GROUP = "aiot-device-service-group";

    private DeviceRepository deviceRepository;
    private StreamOperations<String, Object, Object> streamOperations;
    private SimpleMeterRegistry meterRegistry;
    private DeviceStatusBufferService service;
    private final Set<String> ackedRecordIds = ConcurrentHashMap.newKeySet();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        deviceRepository = mock(DeviceRepository.class);
        StringRedisTemplate stringRedisTemplate = mock(StringRedisTemplate.class);
        // 用默认 Answer 捕获 acknowledge 的 varargs（规避 Mockito 对 String... 与 RecordId... 重载的匹配歧义）。
        streamOperations = mock(StreamOperations.class, invocation -> {
            if ("acknowledge".equals(invocation.getMethod().getName())) {
                Object[] args = invocation.getArguments();
                long captured = 0;
                for (int i = 2; i < args.length; i++) {
                    Object arg = args[i];
                    if (arg instanceof String[] ids) {
                        for (String id : ids) {
                            ackedRecordIds.add(id);
                            captured++;
                        }
                    } else if (arg instanceof String id) {
                        ackedRecordIds.add(id);
                        captured++;
                    }
                }
                return captured;
            }
            return null;
        });
        when(stringRedisTemplate.opsForStream()).thenReturn(streamOperations);
        meterRegistry = new SimpleMeterRegistry();
        service = new DeviceStatusBufferService(deviceRepository, stringRedisTemplate, meterRegistry, STREAM, GROUP, 4);
        ReflectionTestUtils.setField(service, "maxBatchSize", 10000);
        ReflectionTestUtils.setField(service, "maxBufferSize", 100000);
    }

    @AfterEach
    void tearDown() {
        service.destroy();
    }

    @Test
    void flush_shouldNoOpWhenBufferEmpty() {
        service.flush();

        verifyNoInteractions(deviceRepository);
        verify(streamOperations, never()).acknowledge(anyString(), anyString(), ArgumentMatchers.<String>any());
    }

    @Test
    void flush_shouldFlushStatusGroupsConcurrently() throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(2);
        when(deviceRepository.updateStatusByGlobalDeviceIds(anyList(), anyInt())).thenAnswer(invocation -> {
            List<String> ids = invocation.getArgument(0);
            // 若两 status 组非并发执行，则 barrier 超时 → 组失败 → ACK 集合为空，测试失败。
            barrier.await(5, TimeUnit.SECONDS);
            return ids.size();
        });

        service.enqueue("dev-online-1", 1, "r1");
        service.enqueue("dev-offline-1", 2, "r2");

        service.flush();

        assertEquals(Set.of("r1", "r2"), ackedRecordIds);
        assertEquals(2.0, counter("aiot.device.status.flush.success.total"));
        verify(deviceRepository, times(2)).updateStatusByGlobalDeviceIds(anyList(), anyInt());
    }

    @Test
    void flush_shouldNotAckFailedStatusGroup() {
        when(deviceRepository.updateStatusByGlobalDeviceIds(anyList(), eq(1))).thenReturn(1);
        when(deviceRepository.updateStatusByGlobalDeviceIds(anyList(), eq(2)))
                .thenThrow(new RuntimeException("db down"));

        service.enqueue("dev-online-1", 1, "r-ok");
        service.enqueue("dev-offline-1", 2, "r-fail");

        service.flush();

        assertEquals(Set.of("r-ok"), ackedRecordIds);
        assertFalse(ackedRecordIds.contains("r-fail"));
        assertEquals(1.0, counter("aiot.device.status.flush.success.total"));
        assertEquals(1.0, counter("aiot.device.status.flush.failed.total"));
    }

    @Test
    void flush_shouldCountDroppedWhenFewerRowsAffected() {
        when(deviceRepository.updateStatusByGlobalDeviceIds(anyList(), anyInt())).thenReturn(0);

        service.enqueue("dev-1", 1, "r1");
        service.enqueue("dev-2", 1, "r2");

        service.flush();

        assertEquals(2.0, counter("aiot.device.status.flush.dropped.total"));
        assertEquals(2.0, counter("aiot.device.status.flush.success.total"));
        assertEquals(Set.of("r1", "r2"), ackedRecordIds);
    }

    @Test
    void flush_shouldProcessBufferAcrossMultipleRoundsRespectingMaxBatchSize() {
        ReflectionTestUtils.setField(service, "maxBatchSize", 2);
        when(deviceRepository.updateStatusByGlobalDeviceIds(anyList(), anyInt()))
                .thenAnswer(invocation -> ((List<?>) invocation.getArgument(0)).size());

        for (int i = 0; i < 5; i++) {
            service.enqueue("dev-" + i, 1, "r" + i);
        }

        service.flush();
        assertEquals(2, ackedRecordIds.size());

        service.flush();
        assertEquals(4, ackedRecordIds.size());

        service.flush();
        assertEquals(Set.of("r0", "r1", "r2", "r3", "r4"), ackedRecordIds);

        service.flush();
        assertEquals(5, ackedRecordIds.size());
    }

    @Test
    void enqueueConcurrentWithFlush_shouldNotLoseRecords() throws Exception {
        when(deviceRepository.updateStatusByGlobalDeviceIds(anyList(), anyInt()))
                .thenAnswer(invocation -> ((List<?>) invocation.getArgument(0)).size());

        int producers = 4;
        int perProducer = 500;
        int total = producers * perProducer;

        ExecutorService producersPool = Executors.newFixedThreadPool(producers);
        ExecutorService flusherPool = Executors.newSingleThreadExecutor();
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicBoolean producersDone = new AtomicBoolean(false);
        try {
            List<Future<?>> producerFutures = new ArrayList<>();
            for (int p = 0; p < producers; p++) {
                final int producerId = p;
                producerFutures.add(producersPool.submit(() -> {
                    startGate.await();
                    for (int i = 0; i < perProducer; i++) {
                        service.enqueue("dev-" + producerId + "-" + i, (i % 2) + 1, "r-" + producerId + "-" + i);
                    }
                    return null;
                }));
            }

            Future<?> flusher = flusherPool.submit(() -> {
                startGate.await();
                while (!producersDone.get()) {
                    service.flush();
                }
                service.flush();
                return null;
            });

            startGate.countDown();
            for (Future<?> future : producerFutures) {
                future.get(10, TimeUnit.SECONDS);
            }
            producersDone.set(true);
            flusher.get(10, TimeUnit.SECONDS);

            // 排空残余（迭代器弱一致可能遗留少量条目）
            for (int i = 0; i < 3; i++) {
                service.flush();
            }
        } finally {
            producersPool.shutdownNow();
            flusherPool.shutdownNow();
        }

        assertEquals(total, ackedRecordIds.size());
    }

    @Test
    void metrics_shouldExposeFlushConcurrencyAndBatchSize() {
        assertEquals(4.0, gauge("aiot.device.status.flush.concurrency"));
        assertEquals(10000.0, gauge("aiot.device.status.flush.max.batch.size"));
    }

    private double counter(String name) {
        io.micrometer.core.instrument.Counter counter = meterRegistry.find(name).counter();
        return counter == null ? 0.0 : counter.count();
    }

    private double gauge(String name) {
        io.micrometer.core.instrument.Gauge gauge = meterRegistry.find(name).gauge();
        return gauge == null ? -1.0 : gauge.value();
    }
}

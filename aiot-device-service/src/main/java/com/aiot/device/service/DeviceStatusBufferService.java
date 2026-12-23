package com.aiot.device.service;

import com.aiot.device.repository.DeviceRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@Slf4j
@Service
public class DeviceStatusBufferService implements DisposableBean {

    public enum EnqueueResult {
        QUEUED,
        DROPPED_OVERFLOW
    }

    private final DeviceRepository deviceRepository;
    private final StringRedisTemplate stringRedisTemplate;
    private final String deviceStatusStream;
    private final String deviceStatusGroup;
    private final ConcurrentHashMap<String, BufferEntry> statusBuffer = new ConcurrentHashMap<>();
    private final Counter flushSuccessCounter;
    private final Counter flushFailureCounter;
    private final Counter flushDroppedCounter;
    private final Timer flushTimer;
    private final Counter bufferOverflowCounter;
    private final ExecutorService flushExecutor;
    private final int flushConcurrency;
    private final AtomicInteger activeFlushGroups = new AtomicInteger();

    // Implements [P0-E]: 单次 flush 上限默认 20000，支撑 1M 设备 @1 条/分钟（16667 QPS）目标。
    @Value("${aiot.device-status-buffer.max-batch-size:20000}")
    private int maxBatchSize;

    @Value("${aiot.device-status-buffer.max-buffer-size:100000}")
    private int maxBufferSize;

    public DeviceStatusBufferService(
            DeviceRepository deviceRepository,
            StringRedisTemplate stringRedisTemplate,
            MeterRegistry meterRegistry,
            @Value("${aiot.events.device-status-stream:aiot:stream:device-event}") String deviceStatusStream,
            @Value("${aiot.events.device-status-stream-group:aiot-device-service-group}") String deviceStatusGroup,
            @Value("${aiot.device-status-buffer.flush-concurrency:4}") int flushConcurrency) {
        this.deviceRepository = deviceRepository;
        this.stringRedisTemplate = stringRedisTemplate;
        this.deviceStatusStream = deviceStatusStream;
        this.deviceStatusGroup = deviceStatusGroup;
        this.flushConcurrency = Math.max(1, flushConcurrency);
        this.flushExecutor = createFlushExecutor(this.flushConcurrency);
        this.flushSuccessCounter = Counter.builder("aiot.device.status.flush.success.total")
                .description("Total number of device status updates flushed to database")
                .register(meterRegistry);
        this.flushFailureCounter = Counter.builder("aiot.device.status.flush.failed.total")
                .description("Total number of device status updates failed to flush to database")
                .register(meterRegistry);
        this.flushDroppedCounter = Counter.builder("aiot.device.status.flush.dropped.total")
                .description("Total number of device statuses dropped because device record was not found")
                .register(meterRegistry);
        this.flushTimer = Timer.builder("aiot.device.status.flush.duration")
                .description("Device status buffer flush latency")
                .register(meterRegistry);
        this.bufferOverflowCounter = Counter.builder("aiot.device.status.buffer.overflow.total")
                .description("Total device statuses dropped due to buffer full")
                .register(meterRegistry);
        Gauge.builder("aiot.device.status.buffer.pending.size", statusBuffer, ConcurrentHashMap::size)
                .description("Current pending device status count in buffer")
                .register(meterRegistry);
        Gauge.builder("aiot.device.status.flush.concurrency", this, service -> (double) service.flushConcurrency)
                .description("Configured concurrent status-group flush degree")
                .register(meterRegistry);
        Gauge.builder("aiot.device.status.flush.max.batch.size", this, service -> (double) service.maxBatchSize)
                .description("Configured max batch size per flush")
                .register(meterRegistry);
        Gauge.builder("aiot.device.status.flush.active.groups", activeFlushGroups, AtomicInteger::get)
                .description("Status groups currently being flushed")
                .register(meterRegistry);
    }

    // Implements [P0-E]: 有界线程池（固定大小 + 有界队列 + CallerRunsPolicy），提交方兜底执行，任务不丢失。
    private static ExecutorService createFlushExecutor(int concurrency) {
        int poolSize = Math.max(1, concurrency);
        AtomicInteger seq = new AtomicInteger();
        ThreadFactory threadFactory = runnable -> {
            Thread thread = new Thread(runnable, "device-status-flush-" + seq.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
        ThreadPoolExecutor executor = new ThreadPoolExecutor(
                poolSize,
                poolSize,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(poolSize * 4),
                threadFactory,
                new ThreadPoolExecutor.CallerRunsPolicy());
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    // Implements [P0-E]: 关闭时优雅停机，先等待在途刷盘任务结束，超时再强制中断。
    @Override
    public void destroy() {
        flushExecutor.shutdown();
        try {
            if (!flushExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                flushExecutor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            flushExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        log.info("Device status flush executor shut down, concurrency={}", flushConcurrency);
    }

    public EnqueueResult enqueue(String globalDeviceId, Integer status, String recordId) {
        if (!StringUtils.hasText(globalDeviceId) || status == null) {
            return EnqueueResult.QUEUED;
        }
        if (!statusBuffer.containsKey(globalDeviceId) && statusBuffer.size() >= maxBufferSize) {
            bufferOverflowCounter.increment();
            log.warn("Device status buffer full, keep stream record pending for retry, deviceId={}, recordId={}",
                    globalDeviceId, recordId);
            return EnqueueResult.DROPPED_OVERFLOW;
        }
        statusBuffer.compute(globalDeviceId, (key, existing) -> {
            Set<String> recordIds = new LinkedHashSet<>();
            if (existing != null) {
                recordIds.addAll(existing.recordIds);
            }
            if (recordId != null) {
                recordIds.add(recordId);
            }
            return new BufferEntry(status, recordIds);
        });
        return EnqueueResult.QUEUED;
    }

    @Scheduled(fixedDelayString = "${aiot.device-status-buffer.flush-interval-ms:1000}")
    public void flush() {
        if (statusBuffer.isEmpty()) {
            return;
        }

        long startNanos = System.nanoTime();
        List<Map.Entry<String, BufferEntry>> claimed = new ArrayList<>(Math.min(maxBatchSize, statusBuffer.size()));
        for (Map.Entry<String, BufferEntry> entry : statusBuffer.entrySet()) {
            if (statusBuffer.remove(entry.getKey(), entry.getValue())) {
                claimed.add(entry);
                if (claimed.size() >= maxBatchSize) {
                    break;
                }
            }
        }
        if (claimed.isEmpty()) {
            return;
        }

        Map<Integer, List<Map.Entry<String, BufferEntry>>> groupedByStatus = new HashMap<>();
        for (Map.Entry<String, BufferEntry> entry : claimed) {
            groupedByStatus.computeIfAbsent(entry.getValue().status, key -> new ArrayList<>()).add(entry);
        }

        // Implements [P0-E]: 按 status 分组的各组提交到有界线程池并行刷盘，保留 DB 写成功后才 ACK 的 at-least-once 语义。
        List<Future<GroupFlushResult>> futures = new ArrayList<>(groupedByStatus.size());
        for (Map.Entry<Integer, List<Map.Entry<String, BufferEntry>>> group : groupedByStatus.entrySet()) {
            Integer status = group.getKey();
            List<Map.Entry<String, BufferEntry>> entries = group.getValue();
            futures.add(flushExecutor.submit(() -> flushGroup(status, entries)));
        }

        int processed = claimed.size();
        int success = 0;
        int failed = 0;
        int dropped = 0;
        List<String> ackRecordIds = new ArrayList<>();

        for (Future<GroupFlushResult> future : futures) {
            try {
                GroupFlushResult result = future.get();
                success += result.success();
                failed += result.failed();
                dropped += result.dropped();
                ackRecordIds.addAll(result.ackRecordIds());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                log.warn("Interrupted while awaiting device status flush group, keeping records pending for retry", ex);
            } catch (ExecutionException ex) {
                log.warn("Unexpected error flushing device status group, keeping records pending for retry", ex.getCause());
            }
        }

        acknowledgeRecords(ackRecordIds);

        if (success > 0) {
            flushSuccessCounter.increment(success);
        }
        if (failed > 0) {
            flushFailureCounter.increment(failed);
        }
        if (dropped > 0) {
            flushDroppedCounter.increment(dropped);
        }
        flushTimer.record(System.nanoTime() - startNanos, TimeUnit.NANOSECONDS);

        if (success > 0 || failed > 0 || dropped > 0) {
            log.info("Flushed device status buffer, processed={}, success={}, failed={}, dropped={}, acked={}, pending={}",
                    processed, success, failed, dropped, ackRecordIds.size(), statusBuffer.size());
        }
    }

    // Implements [P0-E]: 单个 status 组刷盘；失败组返回空 ACK 集合（不 ACK，保持重试语义）。
    private GroupFlushResult flushGroup(Integer status, List<Map.Entry<String, BufferEntry>> entries) {
        activeFlushGroups.incrementAndGet();
        try {
            List<String> globalDeviceIds = new ArrayList<>(entries.size());
            for (Map.Entry<String, BufferEntry> entry : entries) {
                globalDeviceIds.add(entry.getKey());
            }
            try {
                int affected = deviceRepository.updateStatusByGlobalDeviceIds(globalDeviceIds, status);
                int dropped = Math.max(0, entries.size() - affected);
                List<String> ackRecordIds = new ArrayList<>();
                for (Map.Entry<String, BufferEntry> entry : entries) {
                    ackRecordIds.addAll(entry.getValue().recordIds);
                }
                return new GroupFlushResult(entries.size(), 0, dropped, ackRecordIds);
            } catch (Exception ex) {
                log.warn("Flush device status failed, status={}, batchSize={}", status, entries.size(), ex);
                return new GroupFlushResult(0, entries.size(), 0, List.of());
            }
        } finally {
            activeFlushGroups.decrementAndGet();
        }
    }

    private void acknowledgeRecords(List<String> recordIds) {
        if (recordIds.isEmpty()) {
            return;
        }
        try {
            Long acked = stringRedisTemplate.opsForStream().acknowledge(
                    deviceStatusStream,
                    deviceStatusGroup,
                    recordIds.toArray(new String[0]));
            log.info("Acknowledged device status stream records, stream={}, group={}, count={}",
                    deviceStatusStream, deviceStatusGroup, acked);
        } catch (Exception ex) {
            log.warn("Failed to acknowledge device status stream records, stream={}, group={}, recordIds={}",
                    deviceStatusStream, deviceStatusGroup, recordIds, ex);
        }
    }

    private record GroupFlushResult(int success, int failed, int dropped, List<String> ackRecordIds) {
    }

    private static final class BufferEntry {
        private final Integer status;
        private final Set<String> recordIds;

        private BufferEntry(Integer status, Set<String> recordIds) {
            this.status = status;
            this.recordIds = recordIds;
        }
    }
}

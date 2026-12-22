package com.aiot.rule.repository;

import com.aiot.rule.model.AlarmRecord;
import com.aiot.rule.model.AuditRecord;
import com.aiot.rule.model.WorkOrderRecord;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 运维记录仓储（告警/工单/审计）。
 *
 * <p>Implements [BO-P0-1]：MySQL（{@link OpsMysqlRecordStore}）为 SSOT，Redis Hash 降级为镜像/回退。
 * 当 {@code aiMysqlJdbcTemplate} 可用时，写入 upsert 到 ops_* 表并同时写 Redis 镜像；
 * 读取优先 MySQL，命中失败时回退 Redis；MySQL 不可用时完全回退原有 Redis 行为。</p>
 */
@Slf4j
@Repository
public class OpsRecordRepository {

    private static final String ALARM_STORE_KEY = "aiot:ops:alarms";
    private static final String WORK_ORDER_STORE_KEY = "aiot:ops:work-orders";
    private static final String AUDIT_STORE_KEY = "aiot:ops:audits";

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    private final OpsMysqlRecordStore opsMysqlRecordStore;

    public OpsRecordRepository(RedisTemplate<String, Object> redisTemplate,
                               ObjectMapper objectMapper,
                               OpsMysqlRecordStore opsMysqlRecordStore) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.opsMysqlRecordStore = opsMysqlRecordStore;
    }

    // Implements [BO-P0-1] MySQL SSOT + Redis 镜像双写；MySQL 异常时降级仅写 Redis
    public void saveAlarm(AlarmRecord alarm) {
        if (opsMysqlRecordStore.isAvailable()) {
            try {
                opsMysqlRecordStore.saveAlarm(alarm);
            } catch (Exception ex) {
                log.warn("MySQL 写入告警失败，降级 Redis 镜像, alarmId={}", alarm.getAlarmId(), ex);
            }
        }
        redisTemplate.opsForHash().put(ALARM_STORE_KEY, alarm.getAlarmId(), toJson(alarm));
    }

    // Implements [BO-P0-1] 读 MySQL 优先；未命中/异常回退 Redis 镜像
    public AlarmRecord findAlarmById(String alarmId) {
        if (opsMysqlRecordStore.isAvailable()) {
            try {
                AlarmRecord record = opsMysqlRecordStore.findAlarmById(alarmId);
                if (record != null) {
                    return record;
                }
            } catch (Exception ex) {
                log.warn("MySQL 读取告警失败，降级 Redis, alarmId={}", alarmId, ex);
            }
        }
        return fromJson(redisTemplate.opsForHash().get(ALARM_STORE_KEY, alarmId), AlarmRecord.class);
    }

    // Implements [BO-P0-1] 读 MySQL（过滤 is_deleted=0）；MySQL 不可用/异常回退 Redis
    public List<AlarmRecord> findAllAlarms() {
        if (opsMysqlRecordStore.isAvailable()) {
            try {
                return opsMysqlRecordStore.findAllAlarms();
            } catch (Exception ex) {
                log.warn("MySQL 读取告警列表失败，降级 Redis", ex);
            }
        }
        return redisTemplate.opsForHash().values(ALARM_STORE_KEY).stream()
                .map(v -> fromJson(v, AlarmRecord.class))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    // Implements [BO-P0-1] MySQL SSOT + Redis 镜像双写；MySQL 异常时降级仅写 Redis
    public void saveWorkOrder(WorkOrderRecord workOrder) {
        if (opsMysqlRecordStore.isAvailable()) {
            try {
                opsMysqlRecordStore.saveWorkOrder(workOrder);
            } catch (Exception ex) {
                log.warn("MySQL 写入工单失败，降级 Redis 镜像, workOrderId={}", workOrder.getWorkOrderId(), ex);
            }
        }
        redisTemplate.opsForHash().put(WORK_ORDER_STORE_KEY, workOrder.getWorkOrderId(), toJson(workOrder));
    }

    // Implements [BO-P0-1] 读 MySQL 优先；未命中/异常回退 Redis 镜像
    public WorkOrderRecord findWorkOrderById(String workOrderId) {
        if (opsMysqlRecordStore.isAvailable()) {
            try {
                WorkOrderRecord record = opsMysqlRecordStore.findWorkOrderById(workOrderId);
                if (record != null) {
                    return record;
                }
            } catch (Exception ex) {
                log.warn("MySQL 读取工单失败，降级 Redis, workOrderId={}", workOrderId, ex);
            }
        }
        return fromJson(redisTemplate.opsForHash().get(WORK_ORDER_STORE_KEY, workOrderId), WorkOrderRecord.class);
    }

    // Implements [BO-P0-1] 读 MySQL（过滤 is_deleted=0）；MySQL 不可用/异常回退 Redis
    public List<WorkOrderRecord> findAllWorkOrders() {
        if (opsMysqlRecordStore.isAvailable()) {
            try {
                return opsMysqlRecordStore.findAllWorkOrders();
            } catch (Exception ex) {
                log.warn("MySQL 读取工单列表失败，降级 Redis", ex);
            }
        }
        return redisTemplate.opsForHash().values(WORK_ORDER_STORE_KEY).stream()
                .map(v -> fromJson(v, WorkOrderRecord.class))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    // Implements [BO-P0-1] MySQL SSOT + Redis 镜像双写；MySQL 异常时降级仅写 Redis
    public void saveAudit(AuditRecord audit) {
        if (opsMysqlRecordStore.isAvailable()) {
            try {
                opsMysqlRecordStore.saveAudit(audit);
            } catch (Exception ex) {
                log.warn("MySQL 写入审计失败，降级 Redis 镜像, auditId={}", audit.getAuditId(), ex);
            }
        }
        redisTemplate.opsForHash().put(AUDIT_STORE_KEY, audit.getAuditId(), toJson(audit));
    }

    // Implements [BO-P0-1] 读 MySQL（过滤 is_deleted=0）；MySQL 不可用/异常回退 Redis
    public List<AuditRecord> findAllAudits() {
        if (opsMysqlRecordStore.isAvailable()) {
            try {
                return opsMysqlRecordStore.findAllAudits();
            } catch (Exception ex) {
                log.warn("MySQL 读取审计列表失败，降级 Redis", ex);
            }
        }
        return redisTemplate.opsForHash().values(AUDIT_STORE_KEY).stream()
                .map(v -> fromJson(v, AuditRecord.class))
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("序列化失败", e);
        }
    }

    private <T> T fromJson(Object raw, Class<T> clazz) {
        if (!(raw instanceof String json) || !StringUtils.hasText(json)) {
            return null;
        }
        try {
            return objectMapper.readValue(json, clazz);
        } catch (Exception e) {
            log.warn("反序列化失败, class={}", clazz.getSimpleName(), e);
            return null;
        }
    }
}

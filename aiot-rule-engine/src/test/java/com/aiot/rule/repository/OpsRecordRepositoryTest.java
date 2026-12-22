package com.aiot.rule.repository;

import com.aiot.rule.model.AlarmRecord;
import com.aiot.rule.model.AuditRecord;
import com.aiot.rule.model.WorkOrderRecord;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OpsRecordRepositoryTest {

    private RedisTemplate<String, Object> redisTemplate;
    private HashOperations<String, Object, Object> hashOperations;
    private ObjectMapper objectMapper;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = (RedisTemplate<String, Object>) mock(RedisTemplate.class);
        HashOperations<String, Object, Object> operations = (HashOperations<String, Object, Object>) mock(HashOperations.class);
        hashOperations = operations;
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        objectMapper = new ObjectMapper();
    }

    /** 构造一个 MySQL 不可用（jdbcTemplate == null）的 store，触发纯 Redis 回退路径。 */
    private OpsRecordRepository redisOnlyRepository() {
        return new OpsRecordRepository(redisTemplate, objectMapper, storeWithJdbc(null));
    }

    /** 构造一个 MySQL 可用的 store，JDBC 交互由 mock 的 JdbcTemplate 承接。 */
    private OpsRecordRepository mysqlBackedRepository(JdbcTemplate jdbcTemplate) {
        return new OpsRecordRepository(redisTemplate, objectMapper, storeWithJdbc(jdbcTemplate));
    }

    @SuppressWarnings("unchecked")
    private OpsMysqlRecordStore storeWithJdbc(JdbcTemplate jdbcTemplate) {
        ObjectProvider<JdbcTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(jdbcTemplate);
        return new OpsMysqlRecordStore(provider);
    }

    // ---------------- Redis 回退路径（保留原有断言） ----------------

    @Test
    void shouldDeserializeAuditRecordsFromRedis() throws Exception {
        AuditRecord record = AuditRecord.builder()
                .auditId("audit-1")
                .eventType("AI_CONTROL_PLANE_REDIS_DRAIN")
                .operator("ops-admin")
                .details("{\"accepted\":true}")
                .createdAt(123456789L)
                .build();
        when(hashOperations.values("aiot:ops:audits"))
                .thenReturn(List.of(objectMapper.writeValueAsString(record)));

        List<AuditRecord> audits = redisOnlyRepository().findAllAudits();

        assertEquals(1, audits.size());
        assertEquals("audit-1", audits.get(0).getAuditId());
        assertEquals("ops-admin", audits.get(0).getOperator());
        assertEquals(123456789L, audits.get(0).getCreatedAt());
    }

    @Test
    void shouldDeserializeAlarmRecordsFromRedis() throws Exception {
        AlarmRecord record = AlarmRecord.builder()
                .alarmId("alarm-1")
                .deviceId("device-1")
                .globalDeviceId("g-device-1")
                .authIdentity("auth-device-1")
                .deviceSn("sn-device-1")
                .status("OPEN")
                .createdAt(111L)
                .build();
        when(hashOperations.values("aiot:ops:alarms"))
                .thenReturn(List.of(objectMapper.writeValueAsString(record)));

        List<AlarmRecord> alarms = redisOnlyRepository().findAllAlarms();

        assertEquals(1, alarms.size());
        assertEquals("alarm-1", alarms.get(0).getAlarmId());
        assertEquals("device-1", alarms.get(0).getDeviceId());
        assertEquals("g-device-1", alarms.get(0).getGlobalDeviceId());
        assertEquals("auth-device-1", alarms.get(0).getAuthIdentity());
        assertEquals("sn-device-1", alarms.get(0).getDeviceSn());
        assertEquals("OPEN", alarms.get(0).getStatus());
    }

    @Test
    void shouldDeserializeWorkOrdersFromRedis() throws Exception {
        WorkOrderRecord record = WorkOrderRecord.builder()
                .workOrderId("wo-1")
                .alarmId("alarm-1")
                .deviceId("device-1")
                .globalDeviceId("g-device-1")
                .authIdentity("auth-device-1")
                .deviceSn("sn-device-1")
                .status("PENDING")
                .slaBreached(false)
                .build();
        when(hashOperations.values("aiot:ops:work-orders"))
                .thenReturn(List.of(objectMapper.writeValueAsString(record)));

        List<WorkOrderRecord> workOrders = redisOnlyRepository().findAllWorkOrders();

        assertEquals(1, workOrders.size());
        assertEquals("wo-1", workOrders.get(0).getWorkOrderId());
        assertEquals("alarm-1", workOrders.get(0).getAlarmId());
        assertEquals("g-device-1", workOrders.get(0).getGlobalDeviceId());
        assertEquals("auth-device-1", workOrders.get(0).getAuthIdentity());
        assertEquals("sn-device-1", workOrders.get(0).getDeviceSn());
        assertFalse(Boolean.TRUE.equals(workOrders.get(0).getSlaBreached()));
    }

    @Test
    void shouldSaveAlarmToRedisOnlyWhenMysqlUnavailable() {
        AlarmRecord alarm = AlarmRecord.builder().alarmId("alarm-redis-1").status("NEW").build();

        redisOnlyRepository().saveAlarm(alarm);

        verify(hashOperations).put(eq("aiot:ops:alarms"), eq("alarm-redis-1"), any());
    }

    // ---------------- MySQL 路径 ----------------

    @Test
    void shouldUpsertAlarmWithTenantAndIsDeletedWhenMysqlAvailable() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        AlarmRecord alarm = AlarmRecord.builder()
                .alarmId("alarm-mysql-1")
                .deviceId("device-1")
                .status("NEW")
                .occurredAt(1000L)
                .build();

        mysqlBackedRepository(jdbcTemplate).saveAlarm(alarm);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).update(sqlCaptor.capture(), argsCaptor.capture());

        assertTrue(sqlCaptor.getValue().contains("INSERT INTO ops_alarm"));
        assertTrue(sqlCaptor.getValue().contains("ON DUPLICATE KEY UPDATE"));

        Object[] args = argsCaptor.getValue();
        assertEquals("platform", args[0], "tenant_id 必须显式写入");
        assertEquals("alarm-mysql-1", args[1]);
        assertEquals(1000L, ((Timestamp) args[11]).getTime(), "occurred_at 以 epoch millis 落库");
        assertEquals(0, ((Number) args[args.length - 1]).intValue(), "is_deleted 必须显式写 0");

        // 同时写 Redis 镜像（向后兼容 / 回退）
        verify(hashOperations).put(eq("aiot:ops:alarms"), eq("alarm-mysql-1"), any());
    }

    @Test
    void shouldUpsertWorkOrderWithTinyintSlaBreachedWhenMysqlAvailable() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        WorkOrderRecord workOrder = WorkOrderRecord.builder()
                .workOrderId("wo-mysql-1")
                .alarmId("alarm-mysql-1")
                .status("PENDING")
                .slaMinutes(30)
                .slaBreached(Boolean.TRUE)
                .build();

        mysqlBackedRepository(jdbcTemplate).saveWorkOrder(workOrder);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).update(sqlCaptor.capture(), argsCaptor.capture());

        assertTrue(sqlCaptor.getValue().contains("INSERT INTO ops_work_order"));
        Object[] args = argsCaptor.getValue();
        assertEquals("platform", args[0]);
        assertEquals("wo-mysql-1", args[1]);
        assertEquals(1, ((Number) args[15]).intValue(), "sla_breached 以 tinyint(1) 落库");
        assertEquals(0, ((Number) args[args.length - 1]).intValue());
    }

    @Test
    void shouldUpsertAuditWithTenantAndIsDeletedWhenMysqlAvailable() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        AuditRecord audit = AuditRecord.builder()
                .auditId("audit-mysql-1")
                .eventType("NOTIFICATION_SENT")
                .operator("system")
                .createdAt(5000L)
                .build();

        mysqlBackedRepository(jdbcTemplate).saveAudit(audit);

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> argsCaptor = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).update(sqlCaptor.capture(), argsCaptor.capture());

        assertTrue(sqlCaptor.getValue().contains("INSERT INTO ops_audit"));
        Object[] args = argsCaptor.getValue();
        assertEquals("platform", args[0]);
        assertEquals("audit-mysql-1", args[1]);
        assertEquals(5000L, ((Timestamp) args[7]).getTime());
        assertEquals(0, ((Number) args[args.length - 1]).intValue());
    }

    @Test
    void shouldReadAlarmsFromMysqlFilteringIsDeletedWhenMysqlAvailable() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        AlarmRecord fromMysql = AlarmRecord.builder().alarmId("alarm-src").deviceId("device-src").build();
        when(jdbcTemplate.query(anyString(), any(RowMapper.class))).thenReturn(List.of(fromMysql));

        List<AlarmRecord> alarms = mysqlBackedRepository(jdbcTemplate).findAllAlarms();

        assertEquals(1, alarms.size());
        assertEquals("alarm-src", alarms.get(0).getAlarmId());

        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).query(sqlCaptor.capture(), any(RowMapper.class));
        assertTrue(sqlCaptor.getValue().contains("FROM ops_alarm"));
        assertTrue(sqlCaptor.getValue().contains("is_deleted = 0"), "findAll 必须过滤 is_deleted=0");
        // MySQL 为 SSOT，命中即不读 Redis
        verify(redisTemplate, never()).opsForHash();
    }

    @Test
    void shouldFallbackToRedisWhenMysqlMissOnFindAlarmById() throws Exception {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any())).thenReturn(List.of());
        AlarmRecord redisRecord = AlarmRecord.builder().alarmId("alarm-fallback").status("NEW").build();
        when(hashOperations.get("aiot:ops:alarms", "alarm-fallback"))
                .thenReturn(objectMapper.writeValueAsString(redisRecord));

        AlarmRecord found = mysqlBackedRepository(jdbcTemplate).findAlarmById("alarm-fallback");

        assertEquals("alarm-fallback", Objects.requireNonNull(found).getAlarmId());
        assertEquals("NEW", found.getStatus());
    }

    @Test
    void shouldMapWorkOrderRowFromMysqlColumns() throws Exception {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        ArgumentCaptor<RowMapper<WorkOrderRecord>> mapperCaptor = ArgumentCaptor.forClass(RowMapper.class);
        when(jdbcTemplate.query(anyString(), mapperCaptor.capture())).thenReturn(List.of());

        mysqlBackedRepository(jdbcTemplate).findAllWorkOrders();

        ResultSet rs = mock(ResultSet.class);
        when(rs.getString("work_order_id")).thenReturn("wo-row");
        when(rs.getString("alarm_id")).thenReturn("alarm-row");
        when(rs.getString("status")).thenReturn("RESOLVED");
        when(rs.getObject("sla_minutes")).thenReturn(45);
        when(rs.getInt("sla_minutes")).thenReturn(45);
        when(rs.getObject("sla_breached")).thenReturn(1);
        when(rs.getInt("sla_breached")).thenReturn(1);
        when(rs.getTimestamp("responded_at")).thenReturn(new Timestamp(2000L));
        when(rs.getTimestamp("created_at")).thenReturn(new Timestamp(3000L));

        WorkOrderRecord mapped = mapperCaptor.getValue().mapRow(rs, 0);

        assertEquals("wo-row", mapped.getWorkOrderId());
        assertEquals("alarm-row", mapped.getAlarmId());
        assertEquals("RESOLVED", mapped.getStatus());
        assertEquals(45, mapped.getSlaMinutes());
        assertTrue(mapped.getSlaBreached(), "tinyint(1) -> Boolean true");
        assertEquals(2000L, mapped.getRespondedAt());
        assertEquals(3000L, mapped.getCreatedAt());
        assertNull(mapped.getGlobalDeviceId());
    }
}

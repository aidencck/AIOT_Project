package com.aiot.rule.repository;

import com.aiot.common.tenant.TenantContext;
import com.aiot.rule.model.AlarmRecord;
import com.aiot.rule.model.AuditRecord;
import com.aiot.rule.model.WorkOrderRecord;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.util.List;

/**
 * 运维记录（告警/工单/审计）MySQL 持久化封装。
 *
 * <p>Implements [BO-P0-1]：ops_alarm / ops_work_order / ops_audit 为 SSOT。
 * 沿用 AI 持久化范式（{@link AiMysqlRecordWriter}/{@link AiMysqlRecordReader}）：
 * 注入 {@code aiMysqlJdbcTemplate}（条件创建，MySQL 未启用时为 null）；
 * 写前取 {@link TenantContext#getOrDefault()} 显式注入 tenant_id，时间戳以 epoch millis（bigint）落库。</p>
 *
 * <p>读取不按 tenant_id 过滤（保持原有跨设备总览语义），仅过滤 {@code is_deleted = 0}。</p>
 */
@Slf4j
@Component
public class OpsMysqlRecordStore {

    private static final String ALARM_COLUMNS =
            "alarm_id, rule_id, event_id, device_id, global_device_id, auth_identity, device_sn, event_type, "
                    + "level, status, occurred_at, acknowledged_at, acknowledged_by, resolved_at, resolved_by, "
                    + "created_at, updated_at";

    private static final String WORK_ORDER_COLUMNS =
            "work_order_id, alarm_id, device_id, global_device_id, auth_identity, device_sn, priority, status, "
                    + "assignee, responded_at, resolved_at, result, sla_minutes, due_at, sla_breached, "
                    + "created_at, updated_at";

    private static final String AUDIT_COLUMNS =
            "audit_id, event_type, operator, target_id, details, trace_id, created_at";

    // Implements [BO-P0-1] 显式写 tenant_id + is_deleted，upsert 幂等；PK=alarm_id
    private static final String UPSERT_ALARM_SQL = """
            INSERT INTO ops_alarm
            (tenant_id, alarm_id, rule_id, event_id, device_id, global_device_id, auth_identity, device_sn, event_type,
             level, status, occurred_at, acknowledged_at, acknowledged_by, resolved_at, resolved_by, created_at, updated_at, is_deleted)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
            alarm_id = VALUES(alarm_id),
            rule_id = VALUES(rule_id),
            event_id = VALUES(event_id),
            device_id = VALUES(device_id),
            global_device_id = VALUES(global_device_id),
            auth_identity = VALUES(auth_identity),
            device_sn = VALUES(device_sn),
            event_type = VALUES(event_type),
            level = VALUES(level),
            status = VALUES(status),
            occurred_at = VALUES(occurred_at),
            acknowledged_at = VALUES(acknowledged_at),
            acknowledged_by = VALUES(acknowledged_by),
            resolved_at = VALUES(resolved_at),
            resolved_by = VALUES(resolved_by),
            created_at = VALUES(created_at),
            updated_at = VALUES(updated_at),
            is_deleted = VALUES(is_deleted)
            """;

    // Implements [BO-P0-1] 显式写 tenant_id + is_deleted，upsert 幂等；PK=work_order_id
    private static final String UPSERT_WORK_ORDER_SQL = """
            INSERT INTO ops_work_order
            (tenant_id, work_order_id, alarm_id, device_id, global_device_id, auth_identity, device_sn, priority, status,
             assignee, responded_at, resolved_at, result, sla_minutes, due_at, sla_breached, created_at, updated_at, is_deleted)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
            work_order_id = VALUES(work_order_id),
            alarm_id = VALUES(alarm_id),
            device_id = VALUES(device_id),
            global_device_id = VALUES(global_device_id),
            auth_identity = VALUES(auth_identity),
            device_sn = VALUES(device_sn),
            priority = VALUES(priority),
            status = VALUES(status),
            assignee = VALUES(assignee),
            responded_at = VALUES(responded_at),
            resolved_at = VALUES(resolved_at),
            result = VALUES(result),
            sla_minutes = VALUES(sla_minutes),
            due_at = VALUES(due_at),
            sla_breached = VALUES(sla_breached),
            created_at = VALUES(created_at),
            updated_at = VALUES(updated_at),
            is_deleted = VALUES(is_deleted)
            """;

    // Implements [BO-P0-1] 显式写 tenant_id + is_deleted，upsert 幂等；PK=audit_id
    private static final String UPSERT_AUDIT_SQL = """
            INSERT INTO ops_audit
            (tenant_id, audit_id, event_type, operator, target_id, details, trace_id, created_at, is_deleted)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
            audit_id = VALUES(audit_id),
            event_type = VALUES(event_type),
            operator = VALUES(operator),
            target_id = VALUES(target_id),
            details = VALUES(details),
            trace_id = VALUES(trace_id),
            created_at = VALUES(created_at),
            is_deleted = VALUES(is_deleted)
            """;

    private final JdbcTemplate jdbcTemplate;

    private final RowMapper<AlarmRecord> alarmRowMapper = (rs, rowNum) -> AlarmRecord.builder()
            .alarmId(rs.getString("alarm_id"))
            .ruleId(rs.getString("rule_id"))
            .eventId(rs.getString("event_id"))
            .deviceId(rs.getString("device_id"))
            .globalDeviceId(rs.getString("global_device_id"))
            .authIdentity(rs.getString("auth_identity"))
            .deviceSn(rs.getString("device_sn"))
            .eventType(rs.getString("event_type"))
            .level(rs.getString("level"))
            .status(rs.getString("status"))
            .occurredAt(toEpochMillis(rs.getTimestamp("occurred_at")))
            .acknowledgedAt(toEpochMillis(rs.getTimestamp("acknowledged_at")))
            .acknowledgedBy(rs.getString("acknowledged_by"))
            .resolvedAt(toEpochMillis(rs.getTimestamp("resolved_at")))
            .resolvedBy(rs.getString("resolved_by"))
            .createdAt(toEpochMillis(rs.getTimestamp("created_at")))
            .updatedAt(toEpochMillis(rs.getTimestamp("updated_at")))
            .build();

    private final RowMapper<WorkOrderRecord> workOrderRowMapper = (rs, rowNum) -> WorkOrderRecord.builder()
            .workOrderId(rs.getString("work_order_id"))
            .alarmId(rs.getString("alarm_id"))
            .deviceId(rs.getString("device_id"))
            .globalDeviceId(rs.getString("global_device_id"))
            .authIdentity(rs.getString("auth_identity"))
            .deviceSn(rs.getString("device_sn"))
            .priority(rs.getString("priority"))
            .status(rs.getString("status"))
            .assignee(rs.getString("assignee"))
            .respondedAt(toEpochMillis(rs.getTimestamp("responded_at")))
            .resolvedAt(toEpochMillis(rs.getTimestamp("resolved_at")))
            .result(rs.getString("result"))
            .slaMinutes(rs.getObject("sla_minutes") == null ? null : rs.getInt("sla_minutes"))
            .dueAt(toEpochMillis(rs.getTimestamp("due_at")))
            .slaBreached(rs.getObject("sla_breached") == null ? null : rs.getInt("sla_breached") != 0)
            .createdAt(toEpochMillis(rs.getTimestamp("created_at")))
            .updatedAt(toEpochMillis(rs.getTimestamp("updated_at")))
            .build();

    private final RowMapper<AuditRecord> auditRowMapper = (rs, rowNum) -> AuditRecord.builder()
            .auditId(rs.getString("audit_id"))
            .eventType(rs.getString("event_type"))
            .operator(rs.getString("operator"))
            .targetId(rs.getString("target_id"))
            .details(rs.getString("details"))
            .traceId(rs.getString("trace_id"))
            .createdAt(toEpochMillis(rs.getTimestamp("created_at")))
            .build();

    public OpsMysqlRecordStore(@Qualifier("aiMysqlJdbcTemplate") ObjectProvider<JdbcTemplate> jdbcTemplateProvider) {
        this.jdbcTemplate = jdbcTemplateProvider.getIfAvailable();
    }

    /** MySQL 持久化是否可用（仅在 {@code aiot.ai.persistence.mysql.enabled=true} 且数据源创建时为 true）。 */
    public boolean isAvailable() {
        return jdbcTemplate != null;
    }

    // Implements [BO-P0-1] 写前捕获租户上下文，显式注入 tenant_id
    public void saveAlarm(AlarmRecord alarm) {
        jdbcTemplate.update(UPSERT_ALARM_SQL,
                TenantContext.getOrDefault(),
                alarm.getAlarmId(),
                alarm.getRuleId(),
                alarm.getEventId(),
                alarm.getDeviceId(),
                alarm.getGlobalDeviceId(),
                alarm.getAuthIdentity(),
                alarm.getDeviceSn(),
                alarm.getEventType(),
                alarm.getLevel(),
                alarm.getStatus(),
                toTimestamp(alarm.getOccurredAt()),
                toTimestamp(alarm.getAcknowledgedAt()),
                alarm.getAcknowledgedBy(),
                toTimestamp(alarm.getResolvedAt()),
                alarm.getResolvedBy(),
                toTimestamp(alarm.getCreatedAt()),
                toTimestamp(alarm.getUpdatedAt()),
                0
        );
    }

    public AlarmRecord findAlarmById(String alarmId) {
        List<AlarmRecord> rows = jdbcTemplate.query(
                "SELECT " + ALARM_COLUMNS + " FROM ops_alarm WHERE alarm_id = ? AND is_deleted = 0 LIMIT 1",
                alarmRowMapper,
                alarmId
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    public List<AlarmRecord> findAllAlarms() {
        return jdbcTemplate.query(
                "SELECT " + ALARM_COLUMNS + " FROM ops_alarm WHERE is_deleted = 0",
                alarmRowMapper
        );
    }

    // Implements [BO-P0-1] 写前捕获租户上下文，显式注入 tenant_id
    public void saveWorkOrder(WorkOrderRecord workOrder) {
        jdbcTemplate.update(UPSERT_WORK_ORDER_SQL,
                TenantContext.getOrDefault(),
                workOrder.getWorkOrderId(),
                workOrder.getAlarmId(),
                workOrder.getDeviceId(),
                workOrder.getGlobalDeviceId(),
                workOrder.getAuthIdentity(),
                workOrder.getDeviceSn(),
                workOrder.getPriority(),
                workOrder.getStatus(),
                workOrder.getAssignee(),
                toTimestamp(workOrder.getRespondedAt()),
                toTimestamp(workOrder.getResolvedAt()),
                workOrder.getResult(),
                workOrder.getSlaMinutes(),
                toTimestamp(workOrder.getDueAt()),
                toTinyint(workOrder.getSlaBreached()),
                toTimestamp(workOrder.getCreatedAt()),
                toTimestamp(workOrder.getUpdatedAt()),
                0
        );
    }

    public WorkOrderRecord findWorkOrderById(String workOrderId) {
        List<WorkOrderRecord> rows = jdbcTemplate.query(
                "SELECT " + WORK_ORDER_COLUMNS + " FROM ops_work_order WHERE work_order_id = ? AND is_deleted = 0 LIMIT 1",
                workOrderRowMapper,
                workOrderId
        );
        return rows.isEmpty() ? null : rows.get(0);
    }

    public List<WorkOrderRecord> findAllWorkOrders() {
        return jdbcTemplate.query(
                "SELECT " + WORK_ORDER_COLUMNS + " FROM ops_work_order WHERE is_deleted = 0",
                workOrderRowMapper
        );
    }

    // Implements [BO-P0-1] 写前捕获租户上下文，显式注入 tenant_id
    public void saveAudit(AuditRecord audit) {
        jdbcTemplate.update(UPSERT_AUDIT_SQL,
                TenantContext.getOrDefault(),
                audit.getAuditId(),
                audit.getEventType(),
                audit.getOperator(),
                audit.getTargetId(),
                audit.getDetails(),
                audit.getTraceId(),
                toTimestamp(audit.getCreatedAt()),
                0
        );
    }

    public List<AuditRecord> findAllAudits() {
        return jdbcTemplate.query(
                "SELECT " + AUDIT_COLUMNS + " FROM ops_audit WHERE is_deleted = 0",
                auditRowMapper
        );
    }

    private Long toEpochMillis(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.getTime();
    }

    private Timestamp toTimestamp(Long epochMillis) {
        return epochMillis == null ? null : new Timestamp(epochMillis);
    }

    private Integer toTinyint(Boolean value) {
        return value == null ? null : (value ? 1 : 0);
    }
}

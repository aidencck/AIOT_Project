package com.aiot.rule.service;

import com.aiot.common.dto.device.DeviceStatusSummaryResp;
import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.rule.client.DeviceStatusSummaryClient;
import com.aiot.rule.client.DeviceStatusSyncClient;
import com.aiot.rule.dto.AiBusinessLiveFlowReportSummary;
import com.aiot.rule.dto.AiBusinessLiveFlowStatusView;
import com.aiot.rule.dto.AiControlPlaneDrainReportSummary;
import com.aiot.rule.dto.AiControlPlaneDrainStatusView;
import com.aiot.rule.dto.AiPersistenceStatusResponse;
import com.aiot.rule.dto.DashboardOverviewResponse;
import com.aiot.rule.model.AlarmRecord;
import com.aiot.rule.model.AuditRecord;
import com.aiot.rule.model.RuleDefinition;
import com.aiot.rule.model.WorkOrderRecord;
import com.aiot.rule.repository.OpsRecordRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link OpsClosureService} 条件分支覆盖：告警/工单生命周期、SLA 判定、设备状态同步、
 * 概览聚合与载荷解析的多分支路径（null/空串/非法 JSON/边界值）。
 */
class OpsClosureServiceCoverageTest {

    private OpsRecordRepository opsRecordRepository;
    private AiPersistenceStatusService aiPersistenceStatusService;
    private DeviceIdentityCompatService deviceIdentityCompatService;
    private DeviceStatusSummaryClient deviceStatusSummaryClient;
    private DeviceStatusSyncClient deviceStatusSyncClient;
    private OpsClosureService service;

    @BeforeEach
    void setUp() {
        opsRecordRepository = mock(OpsRecordRepository.class);
        aiPersistenceStatusService = mock(AiPersistenceStatusService.class);
        deviceIdentityCompatService = mock(DeviceIdentityCompatService.class);
        deviceStatusSummaryClient = mock(DeviceStatusSummaryClient.class);
        deviceStatusSyncClient = mock(DeviceStatusSyncClient.class);
        when(deviceIdentityCompatService.matches(any(), any(), any(), any(), any())).thenReturn(true);
        service = new OpsClosureService(
                opsRecordRepository,
                new ObjectMapper(),
                aiPersistenceStatusService,
                deviceIdentityCompatService,
                deviceStatusSummaryClient,
                deviceStatusSyncClient);
    }

    @Test
    void refreshDeviceStatusShouldCoverGuardsOnlineOfflineAndFailure() {
        // null 事件
        service.refreshDeviceStatus(null);
        // eventType 为空
        service.refreshDeviceStatus(DeviceEvent.builder().deviceId("d").build());
        // deviceId 为空
        service.refreshDeviceStatus(DeviceEvent.builder().eventType(DeviceEventType.DEVICE_ONLINE).deviceId(" ").build());
        verify(deviceStatusSyncClient, never()).syncStatus(anyString(), anyInt());

        service.refreshDeviceStatus(DeviceEvent.builder().eventType(DeviceEventType.DEVICE_ONLINE).deviceId("d1").build());
        service.refreshDeviceStatus(DeviceEvent.builder().eventType(DeviceEventType.DEVICE_OFFLINE).deviceId("d2").build());
        verify(deviceStatusSyncClient).syncStatus("d1", 1);
        verify(deviceStatusSyncClient).syncStatus("d2", 2);

        // 同步异常被吞掉（catch 分支）
        doThrow(new RuntimeException("boom")).when(deviceStatusSyncClient).syncStatus("d3", 1);
        service.refreshDeviceStatus(DeviceEvent.builder().eventType(DeviceEventType.DEVICE_ONLINE).deviceId("d3").build());
    }

    @Test
    void getDeviceOpsSummaryShouldAggregateAcrossBranches() {
        when(opsRecordRepository.findAllAlarms()).thenReturn(List.of(
                AlarmRecord.builder().alarmId("a1").status("RESOLVED").createdAt(100L).build(),
                AlarmRecord.builder().alarmId("a2").status("NEW").createdAt(300L).build(),
                AlarmRecord.builder().alarmId("a3").status(null).createdAt(null).build()));
        when(opsRecordRepository.findAllWorkOrders()).thenReturn(List.of(
                WorkOrderRecord.builder().workOrderId("w1").status("RESOLVED").slaBreached(Boolean.TRUE).createdAt(50L).build(),
                WorkOrderRecord.builder().workOrderId("w2").status("OPEN").slaBreached(null).createdAt(null).build(),
                WorkOrderRecord.builder().workOrderId("w3").status("NEW").slaBreached(Boolean.FALSE).createdAt(700L).build()));

        Map<String, Object> summary = service.getDeviceOpsSummary(null);

        assertEquals(3, summary.get("alarmCount"));
        assertEquals(2, summary.get("activeAlarmCount"));
        assertEquals(300L, summary.get("lastAlarmAt"));
        assertEquals(3, summary.get("workOrderCount"));
        assertEquals(2, summary.get("openWorkOrderCount"));
        assertEquals(1, summary.get("slaBreachedCount"));
        assertEquals(700L, summary.get("lastWorkOrderAt"));
    }

    @Test
    void createAlarmAndWorkOrderShouldHonorPayloadLevelAndAutoCreate() {
        when(deviceIdentityCompatService.resolveSnapshot(any(), any(), any(), any()))
                .thenReturn(new DeviceIdentityCompatService.DeviceIdentitySnapshot("d", "g", "auth", "sn"));
        RuleDefinition rule = RuleDefinition.builder().ruleId("rule-1").build();

        // null 载荷 -> 默认 P2 且默认创建工单；eventType/timestamp 为空走 UNKNOWN/now 分支
        service.createAlarmAndWorkOrder(rule,
                DeviceEvent.builder().eventId("e0").deviceId("dev").build(), null);
        ArgumentCaptor<WorkOrderRecord> wo = ArgumentCaptor.forClass(WorkOrderRecord.class);
        verify(opsRecordRepository).saveWorkOrder(wo.capture());
        assertEquals("P2", wo.getValue().getPriority());
        assertEquals(60, wo.getValue().getSlaMinutes());
        verify(opsRecordRepository, times(1)).saveAlarm(any(AlarmRecord.class));

        // 非 JSON -> P2 / 创建
        service.createAlarmAndWorkOrder(rule, DeviceEvent.builder().eventId("e1").eventType(DeviceEventType.DEVICE_OFFLINE).deviceId("dev").build(), "plain");
        // JSON 无 level -> P2
        service.createAlarmAndWorkOrder(rule, DeviceEvent.builder().eventId("e2").eventType(DeviceEventType.DEVICE_OFFLINE).deviceId("dev").timestamp(999L).build(), "{}");
        // P1 + autoCreate=false -> 不创建工单
        service.createAlarmAndWorkOrder(rule, DeviceEvent.builder().eventId("e3").eventType(DeviceEventType.DEVICE_ONLINE).deviceId("dev").build(),
                "{\"level\":\"P1\",\"autoCreateWorkOrder\":false}");
        // 非法 level -> P2；非法 JSON（以 { 开头但解析失败）-> 默认
        service.createAlarmAndWorkOrder(rule, DeviceEvent.builder().eventId("e4").eventType(DeviceEventType.DEVICE_ONLINE).deviceId("dev").build(),
                "{\"level\":\"P9\"}");
        service.createAlarmAndWorkOrder(rule, DeviceEvent.builder().eventId("e5").eventType(DeviceEventType.DEVICE_ONLINE).deviceId("dev").build(),
                "{not-json");

        // e3 显式 autoCreate=false 不建工单；其余 5 次默认创建；告警每次均创建 -> 6 次
        verify(opsRecordRepository, times(5)).saveWorkOrder(any(WorkOrderRecord.class));
        verify(opsRecordRepository, times(6)).saveAlarm(any(AlarmRecord.class));
    }

    @Test
    void alarmLifecycleShouldCoverFoundAndMissing() {
        when(opsRecordRepository.findAlarmById("missing")).thenReturn(null);
        assertThrows(IllegalArgumentException.class, () -> service.acknowledgeAlarm("missing", "ops"));
        assertThrows(IllegalArgumentException.class, () -> service.resolveAlarm("missing", "ops"));

        AlarmRecord alarm = AlarmRecord.builder().alarmId("a1").status("NEW").build();
        when(opsRecordRepository.findAlarmById("a1")).thenReturn(alarm);
        service.acknowledgeAlarm("a1", "ops");
        assertEquals("ACKED", alarm.getStatus());
        service.resolveAlarm("a1", "ops");
        assertEquals("RESOLVED", alarm.getStatus());
        verify(opsRecordRepository, times(2)).saveAlarm(alarm);
    }

    @Test
    void workOrderLifecycleShouldCoverRespondedAtAndAssigneeBranches() {
        when(opsRecordRepository.findWorkOrderById("missing")).thenReturn(null);
        assertThrows(IllegalArgumentException.class, () -> service.claimWorkOrder("missing", "ops"));
        assertThrows(IllegalArgumentException.class, () -> service.resolveWorkOrder("missing", "ops", "ok"));

        WorkOrderRecord fresh = WorkOrderRecord.builder().workOrderId("w1").status("OPEN").respondedAt(null).build();
        when(opsRecordRepository.findWorkOrderById("w1")).thenReturn(fresh);
        service.claimWorkOrder("w1", "alice");
        assertEquals("IN_PROGRESS", fresh.getStatus());
        assertTrue(fresh.getRespondedAt() != null);

        WorkOrderRecord claimed = WorkOrderRecord.builder().workOrderId("w2").status("IN_PROGRESS").respondedAt(555L).assignee("bob").build();
        when(opsRecordRepository.findWorkOrderById("w2")).thenReturn(claimed);
        service.claimWorkOrder("w2", "alice");
        // respondedAt 已存在 -> 保留原值（respondedAt != null 分支）
        assertEquals(555L, claimed.getRespondedAt());

        // assignee 为空 -> 用 operator 回填
        WorkOrderRecord unattended = WorkOrderRecord.builder().workOrderId("w3").status("IN_PROGRESS").assignee(" ").build();
        when(opsRecordRepository.findWorkOrderById("w3")).thenReturn(unattended);
        service.resolveWorkOrder("w3", "carol", "done");
        assertEquals("carol", unattended.getAssignee());
        // assignee 已存在 -> 保留
        WorkOrderRecord assigned = WorkOrderRecord.builder().workOrderId("w4").status("IN_PROGRESS").assignee("bob").build();
        when(opsRecordRepository.findWorkOrderById("w4")).thenReturn(assigned);
        service.resolveWorkOrder("w4", "carol", "done");
        assertEquals("bob", assigned.getAssignee());
    }

    @Test
    void checkAndMarkSlaBreachedShouldCoverContinueAndBreachBranches() {
        when(opsRecordRepository.findAllWorkOrders()).thenReturn(List.of(
                WorkOrderRecord.builder().workOrderId("breach").status("OPEN").slaBreached(Boolean.FALSE).dueAt(0L).build(),
                WorkOrderRecord.builder().workOrderId("resolved").status("RESOLVED").dueAt(0L).build(),
                WorkOrderRecord.builder().workOrderId("already").status("OPEN").slaBreached(Boolean.TRUE).dueAt(0L).build(),
                WorkOrderRecord.builder().workOrderId("nodue").status("OPEN").slaBreached(null).dueAt(null).build(),
                WorkOrderRecord.builder().workOrderId("future").status("OPEN").slaBreached(Boolean.FALSE).dueAt(Long.MAX_VALUE).build()));

        Integer changed = service.checkAndMarkSlaBreached();

        assertEquals(1, changed);
        verify(opsRecordRepository, times(1)).saveWorkOrder(any(WorkOrderRecord.class));
    }

    @Test
    void listAuditsShouldClampLimitBranch() {
        when(opsRecordRepository.findAllAudits()).thenReturn(List.of(
                AuditRecord.builder().auditId("1").createdAt(1L).build(),
                AuditRecord.builder().auditId("2").createdAt(null).build(),
                AuditRecord.builder().auditId("3").createdAt(3L).build()));

        assertEquals(3, service.listAudits(null).size());
        assertEquals(3, service.listAudits(0).size());
        assertEquals(2, service.listAudits(2).size());
        assertEquals(3, service.listAudits(500).size());
    }

    @Test
    void getOverviewShouldCoverEmptyReportsBranch() {
        when(deviceStatusSummaryClient.getStatusSummary())
                .thenReturn(statusSummary(5L, 3L));
        when(opsRecordRepository.findAllAlarms()).thenReturn(List.of(
                AlarmRecord.builder().alarmId("a1").status("NEW").createdAt(null).build()));
        when(opsRecordRepository.findAllWorkOrders()).thenReturn(List.of(
                WorkOrderRecord.builder().workOrderId("w1").status("OPEN").slaBreached(Boolean.TRUE).build()));
        when(aiPersistenceStatusService.getStatus()).thenReturn(AiPersistenceStatusResponse.builder()
                .mysqlEnabled(Boolean.TRUE)
                .readMode("REDIS")
                .controlPlaneDrainStatus(null)
                .businessLiveFlowStatus(null)
                .build());

        DashboardOverviewResponse overview = service.getOverview();

        assertEquals(5, overview.getOnlineDeviceCount().intValue());
        assertEquals(3, overview.getOfflineDeviceCount().intValue());
        // resolved == 0 -> 一次性解决率默认 1.0
        assertEquals(1.0d, overview.getOneTimeResolveRate().doubleValue());
    }

    @Test
    void getOverviewShouldCoverPresentReportsBranch() {
        when(deviceStatusSummaryClient.getStatusSummary()).thenReturn(statusSummary(1L, 1L));
        when(opsRecordRepository.findAllAlarms()).thenReturn(List.of());
        when(opsRecordRepository.findAllWorkOrders()).thenReturn(List.of(
                WorkOrderRecord.builder().workOrderId("w1").status("RESOLVED").result("fixed").slaBreached(Boolean.FALSE).build(),
                WorkOrderRecord.builder().workOrderId("w2").status("RESOLVED").result("需要返工").build(),
                WorkOrderRecord.builder().workOrderId("w3").status("OPEN").result(null).build()));

        AiBusinessLiveFlowReportSummary flowReport = AiBusinessLiveFlowReportSummary.builder()
                .exists(Boolean.TRUE).path("p").scene("OFFLINE_FLAP").build();
        when(deviceIdentityCompatService.enrichBusinessLiveFlow(any())).thenReturn(flowReport);
        AiControlPlaneDrainReportSummary drainReport = AiControlPlaneDrainReportSummary.builder()
                .exists(Boolean.TRUE)
                .requestedStores(java.util.Arrays.asList("write-outbox", " ", null, "case"))
                .build();
        when(aiPersistenceStatusService.getStatus()).thenReturn(AiPersistenceStatusResponse.builder()
                .businessLiveFlowStatus(AiBusinessLiveFlowStatusView.builder().report(flowReport).build())
                .controlPlaneDrainStatus(AiControlPlaneDrainStatusView.builder().report(drainReport).build())
                .build());

        DashboardOverviewResponse overview = service.getOverview();

        assertEquals(Boolean.TRUE, overview.getAiPersistenceBusinessLiveFlowReportExists());
        assertEquals("write-outbox,case", overview.getAiPersistenceControlPlaneDrainReportRequestedStores());
    }

    private DeviceStatusSummaryResp statusSummary(Long online, Long offline) {
        DeviceStatusSummaryResp resp = new DeviceStatusSummaryResp();
        resp.setOnlineCount(online);
        resp.setOfflineCount(offline);
        resp.setTotalCount(online + offline);
        return resp;
    }
}

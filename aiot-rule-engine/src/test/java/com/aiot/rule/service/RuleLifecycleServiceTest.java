package com.aiot.rule.service;

import com.aiot.common.config.RedisUtils;
import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.rule.dto.RuleApproveRequest;
import com.aiot.rule.dto.RuleDraftRequest;
import com.aiot.rule.dto.RuleDraftResponse;
import com.aiot.rule.dto.RuleUpdateRequest;
import com.aiot.rule.model.RuleDefinition;
import com.aiot.rule.repository.AiRuleDraftRepository;
import com.aiot.rule.repository.RuleDefinitionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RuleLifecycleServiceTest {

    private RuleDefinitionRepository ruleDefinitionRepository;
    private RuleActionExecutor ruleActionExecutor;
    private RedisUtils redisUtils;
    private AiRuleDraftRepository aiRuleDraftRepository;
    private RuleDraftDedupService ruleDraftDedupService;
    private RuleLifecycleService ruleLifecycleService;

    @BeforeEach
    void setUp() {
        ruleDefinitionRepository = mock(RuleDefinitionRepository.class);
        ruleActionExecutor = mock(RuleActionExecutor.class);
        redisUtils = mock(RedisUtils.class);
        aiRuleDraftRepository = mock(AiRuleDraftRepository.class);
        // Implements [P0-C] 默认放行草稿唯一键占位（SETNX 成功），聚焦草稿创建主流程
        when(redisUtils.setIfAbsent(anyString(), any(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        ruleDraftDedupService = new RuleDraftDedupService(
                ruleDefinitionRepository,
                redisUtils,
                aiRuleDraftRepository
        );
        ruleLifecycleService = new RuleLifecycleService(
                ruleDefinitionRepository,
                redisUtils,
                ruleActionExecutor,
                mock(OpsClosureService.class),
                ruleDraftDedupService
        );
    }

    @Test
    void shouldApproveDraftAndRecordMetadata() {
        RuleDefinition rule = draftDefinition("rule-1");
        when(ruleDefinitionRepository.findById("rule-1")).thenReturn(rule);
        RuleApproveRequest request = new RuleApproveRequest();
        request.setApprover("approver-1");
        request.setComment("同意");

        RuleDraftResponse response = ruleLifecycleService.approveRule("rule-1", request);

        assertEquals("APPROVED", response.getStatus());
        assertEquals("APPROVED", rule.getStatus());
        assertEquals("approver-1", rule.getApprovedBy());
        assertEquals("同意", rule.getComment());
        assertNotNull(rule.getApprovedAt());
        verify(ruleDefinitionRepository).save(rule);
    }

    @Test
    void shouldRejectApproveWhenRuleIsNotDraft() {
        RuleDefinition rule = draftDefinition("rule-1");
        rule.setStatus("APPROVED");
        when(ruleDefinitionRepository.findById("rule-1")).thenReturn(rule);
        RuleApproveRequest request = new RuleApproveRequest();
        request.setApprover("approver-1");

        assertThrows(IllegalArgumentException.class, () -> ruleLifecycleService.approveRule("rule-1", request));
        verify(ruleDefinitionRepository, never()).save(any(RuleDefinition.class));
    }

    @Test
    void shouldRejectDraftAndRecordReason() {
        RuleDefinition rule = draftDefinition("rule-1");
        when(ruleDefinitionRepository.findById("rule-1")).thenReturn(rule);

        RuleDraftResponse response = ruleLifecycleService.rejectRule("rule-1", "原因不合理");

        assertEquals("REJECTED", response.getStatus());
        assertEquals("REJECTED", rule.getStatus());
        assertEquals("原因不合理", rule.getRejectReason());
        verify(ruleDefinitionRepository).save(rule);
    }

    @Test
    void shouldRejectRejectionWhenRuleIsNotDraft() {
        RuleDefinition rule = draftDefinition("rule-1");
        rule.setStatus("REJECTED");
        when(ruleDefinitionRepository.findById("rule-1")).thenReturn(rule);

        assertThrows(IllegalArgumentException.class, () -> ruleLifecycleService.rejectRule("rule-1", "原因"));
        verify(ruleDefinitionRepository, never()).save(any(RuleDefinition.class));
    }

    @Test
    void shouldNormalizeActionTypeAndSaveDraft() {
        RuleDraftRequest request = new RuleDraftRequest();
        request.setRequirement("设备离线告警");
        request.setActionType("alarm_create");

        RuleDraftResponse response = ruleLifecycleService.draftRule(request);

        assertEquals("ALARM_CREATE", response.getActionType());
        ArgumentCaptor<RuleDefinition> captor = ArgumentCaptor.forClass(RuleDefinition.class);
        verify(ruleDefinitionRepository).save(captor.capture());
        assertEquals("ALARM_CREATE", captor.getValue().getActionType());
        assertEquals("DRAFT", captor.getValue().getStatus());
    }

    @Test
    void shouldRejectUnknownActionTypeInDraft() {
        RuleDraftRequest request = new RuleDraftRequest();
        request.setRequirement("设备离线告警");
        request.setActionType("FOO");

        assertThrows(IllegalArgumentException.class, () -> ruleLifecycleService.draftRule(request));
        verify(ruleDefinitionRepository, never()).save(any(RuleDefinition.class));
    }

    @Test
    void shouldAcceptNotifyActionTypeInDraft() {
        RuleDraftRequest request = new RuleDraftRequest();
        request.setRequirement("规则命中通知到人");
        request.setEventType("DEVICE_OFFLINE");
        request.setActionType("notify");

        RuleDraftResponse response = ruleLifecycleService.draftRule(request);

        assertEquals("NOTIFY", response.getActionType());
        ArgumentCaptor<RuleDefinition> captor = ArgumentCaptor.forClass(RuleDefinition.class);
        verify(ruleDefinitionRepository).save(captor.capture());
        assertEquals("NOTIFY", captor.getValue().getActionType());
    }

    @Test
    void shouldAcceptNotifyActionTypeInUpdateRule() {
        RuleDefinition rule = draftDefinition("rule-1");
        when(ruleDefinitionRepository.findById("rule-1")).thenReturn(rule);
        RuleUpdateRequest request = new RuleUpdateRequest();
        request.setConditionEventType("DEVICE_OFFLINE");
        request.setActionType("NOTIFY");
        request.setActionPayload("{\"channel\":\"WECOM\"}");

        RuleDraftResponse response = ruleLifecycleService.updateRule("rule-1", request);

        assertEquals("NOTIFY", response.getActionType());
        assertEquals("NOTIFY", rule.getActionType());
        verify(ruleDefinitionRepository).save(rule);
    }

    @Test
    void shouldRejectUnknownActionTypeInUpdateRule() {
        RuleDefinition rule = draftDefinition("rule-1");
        when(ruleDefinitionRepository.findById("rule-1")).thenReturn(rule);
        RuleUpdateRequest request = new RuleUpdateRequest();
        request.setConditionEventType("DEVICE_OFFLINE");
        request.setActionType("FOO");

        assertThrows(IllegalArgumentException.class, () -> ruleLifecycleService.updateRule("rule-1", request));
        verify(ruleDefinitionRepository, never()).save(any(RuleDefinition.class));
    }

    @Test
    void shouldListRulesByStatus() {
        when(ruleDefinitionRepository.findByStatus("DRAFT")).thenReturn(List.of(draftDefinition("rule-1")));

        List<RuleDraftResponse> rules = ruleLifecycleService.listRules("DRAFT");

        assertEquals(1, rules.size());
        assertEquals("rule-1", rules.get(0).getRuleId());
    }

    @Test
    void shouldCleanupRulesReferencingDeletedDevice() {
        RuleDefinition matching = draftDefinition("rule-1");
        RuleDefinition other = RuleDefinition.builder()
                .ruleId("rule-2")
                .conditionEventType("DEVICE_OFFLINE")
                .conditionDeviceId("dev-9")
                .actionType("ALARM_CREATE")
                .status("APPROVED")
                .build();
        when(ruleDefinitionRepository.findAll()).thenReturn(List.of(matching, other));

        DeviceEvent event = DeviceEvent.builder()
                .eventId("evt-del")
                .eventType(DeviceEventType.DEVICE_DELETED)
                .deviceId("dev-1")
                .timestamp(System.currentTimeMillis())
                .payload(Map.of("deviceId", "dev-1", "globalDeviceId", "gdev-1"))
                .build();

        ruleLifecycleService.executeByEvent(event);

        verify(ruleDefinitionRepository).deleteById("rule-1");
        verify(ruleDefinitionRepository, never()).deleteById("rule-2");
        verify(ruleActionExecutor, never()).execute(any(RuleDefinition.class), any(DeviceEvent.class));
    }

    @Test
    void shouldCleanupRulesByGlobalDeviceIdFromPayload() {
        RuleDefinition byGlobalId = RuleDefinition.builder()
                .ruleId("rule-global")
                .conditionEventType("DEVICE_OFFLINE")
                .conditionDeviceId("gdev-1")
                .actionType("ALARM_CREATE")
                .status("APPROVED")
                .build();
        when(ruleDefinitionRepository.findAll()).thenReturn(List.of(byGlobalId));

        DeviceEvent event = DeviceEvent.builder()
                .eventId("evt-del-2")
                .eventType(DeviceEventType.DEVICE_DELETED)
                .deviceId("gdev-1")
                .timestamp(System.currentTimeMillis())
                .payload(Map.of("deviceId", "dev-1", "globalDeviceId", "gdev-1"))
                .build();

        ruleLifecycleService.executeByEvent(event);

        verify(ruleDefinitionRepository).deleteById("rule-global");
    }

    // Implements [P0-C] 串行幂等：连续两次提交同一 (eventType, deviceId) 只产生一条草稿
    @Test
    void shouldCreateOnlyOneDraftWhenSameScopeSubmittedTwiceSerially() {
        RuleDraftRequest request = new RuleDraftRequest();
        request.setRequirement("设备离线告警");
        request.setEventType("DEVICE_OFFLINE");
        request.setDeviceId("dev-1");
        request.setActionType("ALARM_CREATE");

        // 第一次：无既有草稿，正常落库
        when(ruleDefinitionRepository.findAll()).thenReturn(List.of());
        RuleDraftResponse first = ruleLifecycleService.draftRule(request);
        ArgumentCaptor<RuleDefinition> captor = ArgumentCaptor.forClass(RuleDefinition.class);
        verify(ruleDefinitionRepository, times(1)).save(captor.capture());

        // 第二次：同 scope 已有 DRAFT，幂等返回既有草稿，不再新增
        when(ruleDefinitionRepository.findAll()).thenReturn(List.of(captor.getValue()));
        RuleDraftResponse second = ruleLifecycleService.draftRule(request);

        assertEquals(first.getRuleId(), second.getRuleId());
        assertEquals("DRAFT", second.getStatus());
        // 关键断言：save 仅被调用一次，未产生第二条草稿
        verify(ruleDefinitionRepository, times(1)).save(any(RuleDefinition.class));
    }

    // Implements [P0-C] 并发 TOCTOU：查重通过后 insert 抛 DuplicateKeyException，落败者幂等返回赢家、不写脏数据
    @Test
    void shouldIdempotentlyReturnWinnerWhenUniqueKeyConflictOnConcurrentCreate() {
        RuleDraftRequest request = new RuleDraftRequest();
        request.setRequirement("设备离线告警");
        request.setEventType("DEVICE_OFFLINE");
        request.setDeviceId("dev-1");
        request.setActionType("ALARM_CREATE");

        RuleDefinition winner = RuleDefinition.builder()
                .ruleId("winner-rule")
                .conditionEventType("DEVICE_OFFLINE")
                .conditionDeviceId("dev-1")
                .actionType("ALARM_CREATE")
                .status("DRAFT")
                .build();
        // ① 查重时无既有草稿（竞态窗口前）；② DB 唯一键冲突回读时才能看到并发赢家
        when(ruleDefinitionRepository.findAll()).thenReturn(List.of(), List.of(winner));
        // 模拟「查重通过但 insert 抛 DuplicateKeyException」：并发/存量占位抢先，唯一键兜底拦截
        doThrow(new DuplicateKeyException("uk_ai_rule_draft_scope"))
                .when(aiRuleDraftRepository).insertDraftClaim(anyString(), anyString(), any());

        RuleDraftResponse response = ruleLifecycleService.draftRule(request);

        assertEquals("winner-rule", response.getRuleId());
        assertEquals("DRAFT", response.getStatus());
        // 关键断言：落败者绝不写入，无重复草稿/脏数据
        verify(ruleDefinitionRepository, never()).save(any(RuleDefinition.class));
        // 释放本方 Redis 占位，允许后续合法重试
        verify(redisUtils).delete(anyString());
    }

    private RuleDefinition draftDefinition(String ruleId) {
        return RuleDefinition.builder()
                .ruleId(ruleId)
                .requirement("requirement")
                .conditionEventType("DEVICE_OFFLINE")
                .conditionDeviceId("dev-1")
                .actionType("ALARM_CREATE")
                .actionPayload("payload")
                .status("DRAFT")
                .build();
    }
}

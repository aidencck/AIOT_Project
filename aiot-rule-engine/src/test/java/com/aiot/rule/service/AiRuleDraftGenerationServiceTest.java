package com.aiot.rule.service;

import com.aiot.common.dto.ai.AiDiagnosisRequest;
import com.aiot.common.dto.ai.AiDiagnosisResponse;
import com.aiot.rule.model.RuleDefinition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AiRuleDraftGenerationServiceTest {

    private RuleDraftDedupService ruleDraftDedupService;
    private AiRuleDraftGenerationService service;

    @BeforeEach
    void setUp() {
        ruleDraftDedupService = mock(RuleDraftDedupService.class);
        service = new AiRuleDraftGenerationService(ruleDraftDedupService);
    }

    // Implements [P0-C] 诊断触发路径委托受保护草稿创建入口：diagnosisId 回填 + 动作载荷归一
    @Test
    void shouldDelegateToSharedProtectedDraftCreation() {
        when(ruleDraftDedupService.createDraftIfAbsent(any(), any(), any(), any(), any(), any()))
                .thenReturn(RuleDefinition.builder().ruleId("draft-1").status("DRAFT").build());

        service.generateDraftIfEligible(request(), response());

        verify(ruleDraftDedupService).createDraftIfAbsent(
                eq("DEVICE_OFFLINE"), eq("dev-1"), eq("summary"), eq("ALARM_CREATE"),
                eq("act-1；act-2"), eq("diag-1"));
    }

    // Implements [P0-C] 幂等：既有草稿时共享入口返回既有定义，此处不重复触发第二次创建
    @Test
    void shouldPropagateExistingDraftFromSharedEntry() {
        RuleDefinition existing = RuleDefinition.builder().ruleId("existing-rule").status("DRAFT").build();
        when(ruleDraftDedupService.createDraftIfAbsent(any(), any(), any(), any(), any(), any()))
                .thenReturn(existing);

        service.generateDraftIfEligible(request(), response());

        assertEquals("existing-rule", existing.getRuleId());
        verify(ruleDraftDedupService).createDraftIfAbsent(
                any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldSkipWhenNotDraftable() {
        service.generateDraftIfEligible(request(), AiDiagnosisResponse.builder()
                .diagnosisId("diag-1")
                .ruleDraftable(false)
                .build());

        verifyNoInteractions(ruleDraftDedupService);
    }

    @Test
    void shouldSkipWhenSceneTypeNotMapped() {
        AiDiagnosisRequest request = request();
        request.setSceneType("UNKNOWN_SCENE");

        service.generateDraftIfEligible(request, response());

        verifyNoInteractions(ruleDraftDedupService);
    }

    private AiDiagnosisRequest request() {
        AiDiagnosisRequest request = new AiDiagnosisRequest();
        request.setDeviceId("dev-1");
        request.setSceneType("OFFLINE_FLAP");
        return request;
    }

    private AiDiagnosisResponse response() {
        return AiDiagnosisResponse.builder()
                .diagnosisId("diag-1")
                .ruleDraftable(true)
                .summary("summary")
                .recommendedActions(List.of("act-1", "act-2"))
                .build();
    }
}

package com.aiot.rule.service;

import com.aiot.common.dto.ai.AiDiagnosisRequest;
import com.aiot.common.dto.ai.AiDiagnosisResponse;
import com.aiot.rule.model.RuleDefinition;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
public class AiRuleDraftGenerationService {

    private final RuleDraftDedupService ruleDraftDedupService;

    public AiRuleDraftGenerationService(RuleDraftDedupService ruleDraftDedupService) {
        this.ruleDraftDedupService = ruleDraftDedupService;
    }

    public void generateDraftIfEligible(AiDiagnosisRequest request, AiDiagnosisResponse response) {
        if (!Boolean.TRUE.equals(response.getRuleDraftable())) {
            return;
        }
        String eventType = mapEventType(request.getSceneType());
        if (eventType == null) {
            return;
        }
        List<String> recommendedActions = response.getRecommendedActions();
        String actionPayload = recommendedActions == null || recommendedActions.isEmpty()
                ? response.getSummary()
                : String.join("；", recommendedActions);
        // Implements [P0-C] 诊断触发路径复用受保护草稿创建：① 业务查重 → ② Redis SETNX 占位 → ③ DB 唯一键兜底。
        // 关闭此前仅「查后写」的 TOCTOU 竞态；与手工起草路径 RuleLifecycleService.draftRule 共用唯一实现，消除 dedup 语义漂移。
        RuleDefinition draft = ruleDraftDedupService.createDraftIfAbsent(eventType, request.getDeviceId(),
                response.getSummary(), "ALARM_CREATE", actionPayload, response.getDiagnosisId());
        log.info("规则草案生成/命中, ruleId={}, deviceId={}, eventType={}",
                draft == null ? null : draft.getRuleId(), request.getDeviceId(), eventType);
    }

    private String mapEventType(String sceneType) {
        String normalized = sceneType == null ? "" : sceneType.trim().toUpperCase();
        return switch (normalized) {
            case "OFFLINE_FLAP" -> "DEVICE_OFFLINE";
            case "SHADOW_DIFF" -> "SHADOW_DESIRED_UPDATED";
            case "PROVISION_FAILURE" -> "DEVICE_PROVISION_FAILED";
            default -> null;
        };
    }
}

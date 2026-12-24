package com.aiot.rule.service;

import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.common.config.RedisUtils;
import com.aiot.rule.dto.RuleApproveRequest;
import com.aiot.rule.dto.RuleDraftRequest;
import com.aiot.rule.dto.RuleDraftResponse;
import com.aiot.rule.dto.RuleUpdateRequest;
import com.aiot.rule.model.RuleDefinition;
import com.aiot.rule.repository.RuleDefinitionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.beans.factory.annotation.Value;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
public class RuleLifecycleService {

    private static final String RULE_EXEC_IDEMPOTENCY_KEY_PREFIX = "aiot:rule:exec:idempotency:";

    /**
     * 规则动作类型白名单（唯一口径）：draftRule / updateRule 共用同一常量，
     * 禁止出现第二份副本导致与 {@code RuleActionExecutor} 分派分支漂移。
     * NOTIFY 由 RuleActionExecutor 实现（经通知中心下发），此处必须放行，否则 AC-Notify 不可达。
     */
    private static final Set<String> ALLOWED_ACTION_TYPES =
            Set.of("WEBHOOK_POST", "ALARM_CREATE", "AI_DIAGNOSE", "ALERT_LOG", "NOTIFY");

    private final RuleDefinitionRepository ruleDefinitionRepository;
    private final RedisUtils redisUtils;
    private final RuleActionExecutor ruleActionExecutor;
    private final OpsClosureService opsClosureService;
    private final RuleDraftDedupService ruleDraftDedupService;

    // 幂等 TTL 需覆盖 pending-reclaim 的重投窗口（maxDeliveryCount × minIdleMs = 10 × 60s = 600s），
    // 取 1800s（30 分钟）留足余量，避免重投后仍命中过期前残留的幂等键。
    @Value("${aiot.rule.execution.idempotency-ttl-seconds:1800}")
    private long executionIdempotencyTtlSeconds;

    public RuleLifecycleService(RuleDefinitionRepository ruleDefinitionRepository,
                                RedisUtils redisUtils,
                                RuleActionExecutor ruleActionExecutor,
                                OpsClosureService opsClosureService,
                                RuleDraftDedupService ruleDraftDedupService) {
        this.ruleDefinitionRepository = ruleDefinitionRepository;
        this.redisUtils = redisUtils;
        this.ruleActionExecutor = ruleActionExecutor;
        this.opsClosureService = opsClosureService;
        this.ruleDraftDedupService = ruleDraftDedupService;
    }

    public RuleDraftResponse draftRule(RuleDraftRequest request) {
        String eventType = StringUtils.hasText(request.getEventType())
                ? request.getEventType().trim().toUpperCase()
                : "DEVICE_OFFLINE";
        try {
            DeviceEventType.valueOf(eventType);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("非法事件类型: " + eventType);
        }
        String actionType = StringUtils.hasText(request.getActionType())
                ? request.getActionType().trim().toUpperCase()
                : "ALARM_CREATE";
        if (!ALLOWED_ACTION_TYPES.contains(actionType)) {
            throw new IllegalArgumentException("非法动作类型: " + actionType);
        }
        String actionPayload = StringUtils.hasText(request.getActionPayload())
                ? request.getActionPayload()
                : (StringUtils.hasText(request.getRequirement()) ? request.getRequirement() : "设备离线时发送告警");

        // Implements [P0-C] 草稿唯一性防护统一入口：三层防线（① 业务查重 → ② Redis SETNX 占位 → ③ DB 唯一键兜底）
        // 全部由 RuleDraftDedupService 承载，供手工起草与诊断触发起草共用，消除两条路径 dedup 语义漂移。
        return toResponse(ruleDraftDedupService.createDraftIfAbsent(eventType, request.getDeviceId(),
                request.getRequirement(), actionType, actionPayload, null));
    }

    public RuleDraftResponse approveRule(String ruleId, RuleApproveRequest request) {
        RuleDefinition rule = getRule(ruleId);
        if (!"DRAFT".equals(rule.getStatus())) {
            throw new IllegalArgumentException("仅草稿状态可审批，当前状态: " + rule.getStatus());
        }
        rule.setStatus("APPROVED");
        rule.setApprovedBy(request.getApprover());
        rule.setComment(request.getComment());
        rule.setApprovedAt(System.currentTimeMillis());
        saveRule(rule);
        // Implements [P0-C] 草稿离开 DRAFT：释放唯一键占位，允许同一 (事件类型, 设备) 重新起草
        ruleDraftDedupService.releaseDraftClaim(rule.getConditionEventType(), rule.getConditionDeviceId());
        return toResponse(rule);
    }

    public RuleDraftResponse rejectRule(String ruleId, String rejectReason) {
        RuleDefinition rule = getRule(ruleId);
        if (!"DRAFT".equals(rule.getStatus())) {
            throw new IllegalArgumentException("仅草稿状态可驳回，当前状态: " + rule.getStatus());
        }
        rule.setStatus("REJECTED");
        rule.setRejectReason(rejectReason);
        saveRule(rule);
        // Implements [P0-C] 草稿离开 DRAFT：释放唯一键占位，允许同一 (事件类型, 设备) 重新起草
        ruleDraftDedupService.releaseDraftClaim(rule.getConditionEventType(), rule.getConditionDeviceId());
        return toResponse(rule);
    }

    public RuleDraftResponse updateRule(String ruleId, RuleUpdateRequest request) {
        RuleDefinition rule = getRule(ruleId);
        if (!"DRAFT".equals(rule.getStatus())) {
            throw new IllegalArgumentException("仅草稿状态可更新，当前状态: " + rule.getStatus());
        }
        String oldEventType = rule.getConditionEventType();
        String oldDeviceId = rule.getConditionDeviceId();
        String eventType = request.getConditionEventType().trim().toUpperCase();
        try {
            DeviceEventType.valueOf(eventType);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("非法事件类型: " + eventType);
        }
        String actionType = request.getActionType().trim().toUpperCase();
        if (!ALLOWED_ACTION_TYPES.contains(actionType)) {
            throw new IllegalArgumentException("非法动作类型: " + actionType);
        }
        rule.setConditionEventType(eventType);
        rule.setConditionDeviceId(request.getConditionDeviceId());
        rule.setActionType(actionType);
        rule.setActionPayload(request.getActionPayload());
        saveRule(rule);
        // Implements [P0-C] 草稿唯一键 scope 迁移：scope 变更时释放旧占位，避免旧 (事件类型, 设备) 残留占位
        // 阻断后续合法重新起草；新 scope 由既有 findAll 查重兜底（更新不新增草稿，无需重新抢占）。
        if (!Objects.equals(oldEventType, eventType) || !Objects.equals(oldDeviceId, rule.getConditionDeviceId())) {
            ruleDraftDedupService.releaseDraftClaim(oldEventType, oldDeviceId);
        }
        return toResponse(rule);
    }

    public void deleteRule(String ruleId) {
        RuleDefinition rule = getRule(ruleId);
        if (!"DRAFT".equals(rule.getStatus())) {
            throw new IllegalArgumentException("仅草稿状态可删除，当前状态: " + rule.getStatus());
        }
        ruleDefinitionRepository.deleteById(ruleId);
        // Implements [P0-C] 草稿删除：一并释放唯一键占位，允许同一 (事件类型, 设备) 重新起草
        ruleDraftDedupService.releaseDraftClaim(rule.getConditionEventType(), rule.getConditionDeviceId());
    }

    public List<RuleDraftResponse> listRules(String status) {
        return ruleDefinitionRepository.findByStatus(status).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    public void executeByEvent(DeviceEvent event) {
        if (event == null) {
            return;
        }
        opsClosureService.refreshDeviceStatus(event);
        if (event.getEventType() == DeviceEventType.DEVICE_DELETED) {
            cleanupRulesForDeletedDevice(event);
            return;
        }
        for (RuleDefinition rule : ruleDefinitionRepository.findByEventType(
                event.getEventType() == null ? null : event.getEventType().name())) {
            if (!"APPROVED".equals(rule.getStatus())) {
                continue;
            }
            boolean matchEventType = event.getEventType() != null
                    && event.getEventType().name().equalsIgnoreCase(rule.getConditionEventType());
            if (!matchEventType) {
                continue;
            }
            if (StringUtils.hasText(rule.getConditionDeviceId())
                    && !rule.getConditionDeviceId().equals(event.getDeviceId())) {
                continue;
            }
            if (!tryAcquireExecution(rule, event)) {
                log.info("Skip duplicate rule execution, ruleId={}, eventId={}, deviceId={}",
                        rule.getRuleId(), event.getEventId(), event.getDeviceId());
                continue;
            }
            ruleActionExecutor.execute(rule, event);
        }
    }

    /**
     * 设备删除级联：清理所有以该设备为条件的规则，避免设备已删仍残留幽灵规则引用。
     * 兼容 canonical(globalDeviceId) 与历史 deviceId 主键两种标识。
     */
    private void cleanupRulesForDeletedDevice(DeviceEvent event) {
        Set<String> identities = new HashSet<>();
        if (StringUtils.hasText(event.getDeviceId())) {
            identities.add(event.getDeviceId());
        }
        Object payload = event.getPayload();
        if (payload instanceof Map<?, ?> map) {
            addIdentity(identities, map.get("deviceId"));
            addIdentity(identities, map.get("globalDeviceId"));
        }
        if (identities.isEmpty()) {
            return;
        }
        for (RuleDefinition rule : ruleDefinitionRepository.findAll()) {
            String conditionDeviceId = rule.getConditionDeviceId();
            if (StringUtils.hasText(conditionDeviceId) && identities.contains(conditionDeviceId)) {
                ruleDefinitionRepository.deleteById(rule.getRuleId());
                log.info("已清理设备删除后的规则引用, ruleId={}, deviceId={}", rule.getRuleId(), conditionDeviceId);
            }
        }
    }

    private void addIdentity(Set<String> identities, Object value) {
        if (value != null && StringUtils.hasText(String.valueOf(value))) {
            identities.add(String.valueOf(value));
        }
    }

    private RuleDefinition getRule(String ruleId) {
        RuleDefinition rule = ruleDefinitionRepository.findById(ruleId);
        if (rule == null) {
            throw new IllegalArgumentException("Rule not found: " + ruleId);
        }
        return rule;
    }

    private void saveRule(RuleDefinition rule) {
        ruleDefinitionRepository.save(rule);
    }

    private List<RuleDefinition> loadAllRules() {
        return ruleDefinitionRepository.findAll();
    }

    private boolean tryAcquireExecution(RuleDefinition rule, DeviceEvent event) {
        String rawEventId = StringUtils.hasText(event.getEventId())
                ? event.getEventId()
                : String.format("%s-%s-%s", event.getDeviceId(), event.getEventType(), event.getTimestamp());
        String key = RULE_EXEC_IDEMPOTENCY_KEY_PREFIX + rule.getRuleId() + ":" + rawEventId;
        return redisUtils.setIfAbsent(key, "1", executionIdempotencyTtlSeconds, TimeUnit.SECONDS);
    }

    private RuleDraftResponse toResponse(RuleDefinition rule) {
        return RuleDraftResponse.builder()
                .ruleId(rule.getRuleId())
                .conditionEventType(rule.getConditionEventType())
                .conditionDeviceId(rule.getConditionDeviceId())
                .actionType(rule.getActionType())
                .actionPayload(rule.getActionPayload())
                .status(rule.getStatus())
                .build();
    }
}

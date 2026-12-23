package com.aiot.rule.service;

import com.aiot.common.event.DeviceEvent;
import com.aiot.common.event.DeviceEventType;
import com.aiot.common.api.ResultCode;
import com.aiot.common.config.RedisUtils;
import com.aiot.common.exception.BusinessException;
import com.aiot.rule.dto.RuleApproveRequest;
import com.aiot.rule.dto.RuleDraftRequest;
import com.aiot.rule.dto.RuleDraftResponse;
import com.aiot.rule.dto.RuleUpdateRequest;
import com.aiot.rule.model.RuleDefinition;
import com.aiot.rule.repository.AiRuleDraftRepository;
import com.aiot.rule.repository.RuleDefinitionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.beans.factory.annotation.Value;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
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

    /**
     * 规则草稿「唯一键占位」Redis key 前缀（Implements [P0-C]）。
     * <p>语义：key = 前缀 + {@code conditionEventType} + ":" + {@code conditionDeviceId}，代表一条活跃草稿
     * 对 (事件类型, 设备) 这一 natural unique scope 的所有权。创建路径用 SETNX 原子占位，
     * 把「查重 → 写入」之间的窗口压成一次原子操作，关闭 TOCTOU（Time-Of-Check-To-Time-Of-Use）竞态。</p>
     */
    private static final String RULE_DRAFT_CLAIM_KEY_PREFIX = "aiot:rule:draft:claim:";

    private final RuleDefinitionRepository ruleDefinitionRepository;
    private final RedisUtils redisUtils;
    private final RuleActionExecutor ruleActionExecutor;
    private final OpsClosureService opsClosureService;
    private final AiRuleDraftRepository aiRuleDraftRepository;

    // 幂等 TTL 需覆盖 pending-reclaim 的重投窗口（maxDeliveryCount × minIdleMs = 10 × 60s = 600s），
    // 取 1800s（30 分钟）留足余量，避免重投后仍命中过期前残留的幂等键。
    @Value("${aiot.rule.execution.idempotency-ttl-seconds:1800}")
    private long executionIdempotencyTtlSeconds;

    // Implements [P0-C] 草稿唯一键占位 TTL：仅需覆盖「查重 → 写入」这一原子窗口（毫秒级），
    // 过期后由既有 findAll 查重兜底，故取 60s 即可，避免长占位误伤合法重新起草。
    @Value("${aiot.rule.draft.dedup-claim-ttl-seconds:60}")
    private long draftDedupClaimTtlSeconds;

    public RuleLifecycleService(RuleDefinitionRepository ruleDefinitionRepository,
                                RedisUtils redisUtils,
                                RuleActionExecutor ruleActionExecutor,
                                OpsClosureService opsClosureService,
                                AiRuleDraftRepository aiRuleDraftRepository) {
        this.ruleDefinitionRepository = ruleDefinitionRepository;
        this.redisUtils = redisUtils;
        this.ruleActionExecutor = ruleActionExecutor;
        this.opsClosureService = opsClosureService;
        this.aiRuleDraftRepository = aiRuleDraftRepository;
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

        // Implements [P0-C] ① 业务查重：与 AiRuleDraftGenerationService 同口径——(conditionEventType, conditionDeviceId)
        // 已存在 DRAFT 草稿即视为重复起草，幂等返回既有草稿（API 语义一致：重复提交不报错、不产生第二条）。
        RuleDefinition existing = findActiveDraft(eventType, request.getDeviceId());
        if (existing != null) {
            log.info("规则草稿已存在，幂等返回既有草稿, deviceId={}, eventType={}, ruleId={}",
                    request.getDeviceId(), eventType, existing.getRuleId());
            return toResponse(existing);
        }

        String ruleId = UUID.randomUUID().toString();
        String claimKey = draftClaimKey(eventType, request.getDeviceId());
        // Implements [P0-C] ② Redis 原子 SETNX 占位：把「查重 ① → 写入」之间的窗口压成一次原子操作，
        // 并发下仅一个请求取得 (eventType, deviceId) 所有权；落败者回读既有草稿幂等返回，从源头关闭 TOCTOU 窗口。
        if (!redisUtils.setIfAbsent(claimKey, ruleId, draftDedupClaimTtlSeconds, TimeUnit.SECONDS)) {
            RuleDefinition concurrent = findActiveDraft(eventType, request.getDeviceId());
            if (concurrent != null) {
                log.info("规则草稿并发占位，幂等返回既有草稿, deviceId={}, eventType={}, ruleId={}",
                        request.getDeviceId(), eventType, concurrent.getRuleId());
                return toResponse(concurrent);
            }
            log.warn("规则草稿起草并发占位冲突且未回读到既有草稿, deviceId={}, eventType={}",
                    request.getDeviceId(), eventType);
            throw new BusinessException(ResultCode.IDEMPOTENT_REPLAY, "草稿正在创建中，请勿重复提交");
        }

        RuleDefinition rule = RuleDefinition.builder()
                .ruleId(ruleId)
                .requirement(request.getRequirement())
                .conditionEventType(eventType)
                .conditionDeviceId(request.getDeviceId())
                .actionType(actionType)
                .actionPayload(actionPayload)
                .status("DRAFT")
                .build();
        try {
            // Implements [P0-C] ③ DB 唯一键兜底：MySQL 持久化开启时先在 ai_rule_draft 抢占
            // uk_ai_rule_draft_scope (condition_event_type, condition_device_id) 唯一键，冲突由 MySQL 抛错、
            // 经 Spring 持久化异常转换器转为 DuplicateKeyException；MySQL 关闭时该步整体降级为 no-op。
            aiRuleDraftRepository.insertDraftClaim(ruleId, eventType, request.getDeviceId());
            saveRule(rule);
        } catch (DuplicateKeyException ex) {
            // Implements [P0-C] TOCTOU 关闭分支：查重（①）与本写入之间被并发/存量占位抢先，(event_type, device_id)
            // 唯一键兜底拦截。此处释放本方 Redis 占位并回读既有草稿做幂等返回——保证两并发请求只有一个真正写入，
            // 落败者不产生重复草稿、不落脏数据、不抛 500。
            redisUtils.delete(claimKey);
            RuleDefinition winner = findActiveDraft(eventType, request.getDeviceId());
            if (winner != null) {
                log.info("规则草稿唯一键冲突，幂等返回既有草稿, deviceId={}, eventType={}, ruleId={}",
                        request.getDeviceId(), eventType, winner.getRuleId());
                return toResponse(winner);
            }
            log.warn("规则草稿唯一键冲突但未回读到既有草稿, deviceId={}, eventType={}",
                    request.getDeviceId(), eventType);
            throw ex;
        }
        return toResponse(rule);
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
        releaseDraftClaim(rule.getConditionEventType(), rule.getConditionDeviceId());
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
        releaseDraftClaim(rule.getConditionEventType(), rule.getConditionDeviceId());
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
            releaseDraftClaim(oldEventType, oldDeviceId);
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
        releaseDraftClaim(rule.getConditionEventType(), rule.getConditionDeviceId());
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

    /**
     * Implements [P0-C] 业务查重：在 DRAFT 草稿集合中查找与 (eventType, deviceId) 同 scope 的活跃草稿。
     * <p>口径与 {@code AiRuleDraftGenerationService.generateDraftIfEligible} 完全一致，避免两处 dedup 语义漂移。</p>
     */
    private RuleDefinition findActiveDraft(String eventType, String deviceId) {
        return ruleDefinitionRepository.findAll().stream()
                .filter(rule -> "DRAFT".equals(rule.getStatus()))
                .filter(rule -> Objects.equals(eventType, rule.getConditionEventType()))
                .filter(rule -> Objects.equals(deviceId, rule.getConditionDeviceId()))
                .findFirst()
                .orElse(null);
    }

    /** Implements [P0-C] 草稿唯一键占位 key；deviceId 为空（全局规则）时以 "*" 归一，保证同一 scope 同一 key。 */
    private String draftClaimKey(String eventType, String deviceId) {
        return RULE_DRAFT_CLAIM_KEY_PREFIX + eventType + ":" + (StringUtils.hasText(deviceId) ? deviceId : "*");
    }

    /** Implements [P0-C] 释放草稿唯一键占位（Redis 占位 + DB 兜底行），草稿离开 DRAFT 时调用。 */
    private void releaseDraftClaim(String eventType, String deviceId) {
        redisUtils.delete(draftClaimKey(eventType, deviceId));
        aiRuleDraftRepository.deleteDraftClaim(eventType, deviceId);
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

package com.aiot.rule.service;

import com.aiot.common.api.ResultCode;
import com.aiot.common.config.RedisUtils;
import com.aiot.common.exception.BusinessException;
import com.aiot.rule.model.RuleDefinition;
import com.aiot.rule.repository.AiRuleDraftRepository;
import com.aiot.rule.repository.RuleDefinitionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Implements [P0-C] 规则草稿唯一性防护（两条起草路径唯一实现）。
 *
 * <p>把「活跃草稿对 ({@code conditionEventType}, {@code conditionDeviceId}) 这一 natural unique scope
 * 的所有权」收敛到单一组件，供手工起草（{@link RuleLifecycleService#draftRule}）与诊断触发起草
 * （{@link AiRuleDraftGenerationService#generateDraftIfEligible}）共用，消除此前两条路径 dedup 语义漂移
 * （诊断路径原仅「查后写」，无 SETNX / 唯一键兜底，存在 TOCTOU）。</p>
 *
 * <p><b>依赖方向（解耦约束）</b>：本组件仅依赖 {@link RuleDefinitionRepository} / {@link RedisUtils} /
 * {@link AiRuleDraftRepository} 三个叶子仓储，不反向依赖任何应用服务，从而避免与
 * {@code RuleActionExecutor → AiDiagnosisService} 形成 Bean 环（构造器注入下 Spring 默认拒环）。</p>
 *
 * <p><b>三层防护</b>：</p>
 * <ol>
 *   <li>① 业务查重：已存在同 (eventType, deviceId) 活跃草稿即幂等返回（重复提交不报错、不产生第二条）。</li>
 *   <li>② Redis 原子 SETNX 占位：把「查重 ① → 写入」之间的窗口压成一次原子操作，并发下仅一个请求取得
 *       (eventType, deviceId) 所有权，从源头关闭 TOCTOU。</li>
 *   <li>③ DB 唯一键兜底：MySQL 持久化开启时先在 ai_rule_draft 抢占 uk_ai_rule_draft_scope
 *       (condition_event_type, condition_device_id) 唯一键，冲突经 Spring 转为 {@link DuplicateKeyException}；
 *       MySQL 关闭时该步整体降级为 no-op。</li>
 * </ol>
 */
@Slf4j
@Service
public class RuleDraftDedupService {

    /**
     * 规则草稿「唯一键占位」Redis key 前缀（Implements [P0-C]）。
     * <p>语义：key = 前缀 + {@code conditionEventType} + ":" + {@code conditionDeviceId}，代表一条活跃草稿
     * 对该 natural unique scope 的所有权。创建路径用 SETNX 原子占位，关闭 TOCTOU 竞态。</p>
     */
    private static final String RULE_DRAFT_CLAIM_KEY_PREFIX = "aiot:rule:draft:claim:";

    // Implements [P0-C] 草稿唯一键占位 TTL：仅需覆盖「查重 → 写入」这一原子窗口（毫秒级），
    // 过期后由既有 findAll 查重兜底，故取 60s 即可，避免长占位误伤合法重新起草。
    @Value("${aiot.rule.draft.dedup-claim-ttl-seconds:60}")
    private long draftDedupClaimTtlSeconds;

    private final RuleDefinitionRepository ruleDefinitionRepository;
    private final RedisUtils redisUtils;
    private final AiRuleDraftRepository aiRuleDraftRepository;

    public RuleDraftDedupService(RuleDefinitionRepository ruleDefinitionRepository,
                                 RedisUtils redisUtils,
                                 AiRuleDraftRepository aiRuleDraftRepository) {
        this.ruleDefinitionRepository = ruleDefinitionRepository;
        this.redisUtils = redisUtils;
        this.aiRuleDraftRepository = aiRuleDraftRepository;
    }

    /**
     * Implements [P0-C] 受保护草稿创建（两条起草路径唯一实现）。
     *
     * @param diagnosisId 诊断关联 ID（手工起草路径传 null）
     * @return 既有或新建的草稿定义（调用方据此幂等返回）
     * @throws BusinessException 并发占位冲突且未回读到既有草稿时抛出（调用方需幂等兜底）
     */
    public RuleDefinition createDraftIfAbsent(String eventType, String deviceId, String requirement,
                                              String actionType, String actionPayload, String diagnosisId) {
        // ① 业务查重
        RuleDefinition existing = findActiveDraft(eventType, deviceId);
        if (existing != null) {
            log.info("规则草稿已存在，幂等返回既有草稿, deviceId={}, eventType={}, ruleId={}",
                    deviceId, eventType, existing.getRuleId());
            return existing;
        }

        String ruleId = UUID.randomUUID().toString();
        String claimKey = draftClaimKey(eventType, deviceId);
        // ② Redis 原子 SETNX 占位
        if (!redisUtils.setIfAbsent(claimKey, ruleId, draftDedupClaimTtlSeconds, TimeUnit.SECONDS)) {
            RuleDefinition concurrent = findActiveDraft(eventType, deviceId);
            if (concurrent != null) {
                log.info("规则草稿并发占位，幂等返回既有草稿, deviceId={}, eventType={}, ruleId={}",
                        deviceId, eventType, concurrent.getRuleId());
                return concurrent;
            }
            log.warn("规则草稿起草并发占位冲突且未回读到既有草稿, deviceId={}, eventType={}", deviceId, eventType);
            throw new BusinessException(ResultCode.IDEMPOTENT_REPLAY, "草稿正在创建中，请勿重复提交");
        }

        RuleDefinition rule = RuleDefinition.builder()
                .ruleId(ruleId)
                .requirement(requirement)
                .conditionEventType(eventType)
                .conditionDeviceId(deviceId)
                .actionType(actionType)
                .actionPayload(actionPayload)
                .status("DRAFT")
                .diagnosisId(diagnosisId)
                .build();
        try {
            // ③ DB 唯一键兜底（MySQL 持久化关闭时降级为 no-op）
            aiRuleDraftRepository.insertDraftClaim(ruleId, eventType, deviceId);
            ruleDefinitionRepository.save(rule);
        } catch (DuplicateKeyException ex) {
            // TOCTOU 关闭分支：查重（①）与本写入之间被并发/存量占位抢先，(event_type, device_id) 唯一键兜底拦截。
            // 释放本方 Redis 占位并回读既有草稿做幂等返回——保证两并发请求只有一个真正写入，落败者不落脏数据、不抛 500。
            redisUtils.delete(claimKey);
            RuleDefinition winner = findActiveDraft(eventType, deviceId);
            if (winner != null) {
                log.info("规则草稿唯一键冲突，幂等返回既有草稿, deviceId={}, eventType={}, ruleId={}",
                        deviceId, eventType, winner.getRuleId());
                return winner;
            }
            log.warn("规则草稿唯一键冲突但未回读到既有草稿, deviceId={}, eventType={}", deviceId, eventType);
            throw ex;
        }
        return rule;
    }

    /** Implements [P0-C] 释放草稿唯一键占位（Redis 占位 + DB 兜底行），草稿离开 DRAFT 时调用。 */
    public void releaseDraftClaim(String eventType, String deviceId) {
        redisUtils.delete(draftClaimKey(eventType, deviceId));
        aiRuleDraftRepository.deleteDraftClaim(eventType, deviceId);
    }

    /**
     * Implements [P0-C] 业务查重：在 DRAFT 草稿集合中查找与 (eventType, deviceId) 同 scope 的活跃草稿。
     * <p>两条起草路径共用本口径，避免 dedup 语义漂移。</p>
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
}

package com.aiot.rule.repository;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * AI 规则草稿唯一键登记仓储（MySQL 持久化兜底）。
 *
 * <p>仅承载「活跃草稿业务唯一键」的落库与释放，供 {@code RuleLifecycleService.draftRule}
 * 在并发下由唯一索引 {@code uk_ai_rule_draft_scope} 兜底（插入冲突经 Spring 转换为
 * {@code DuplicateKeyException}）。规则草稿正文仍存 Redis {@code aiot:rule:definitions}，
 * 本仓储只做唯一键占位。</p>
 *
 * <p>MySQL 分组持久化默认关闭（{@code aiot.ai.persistence.mysql.enabled=false}，
 * 且 rule-engine 排除 {@code DataSourceAutoConfiguration}），此时 {@link JdbcTemplate}
 * 不可用，本仓储整体降级为 no-op，不阻断主流程。</p>
 */
@Slf4j
@Repository
public class AiRuleDraftRepository {

    // Implements [P0-C] DB 唯一键兜底：并发下靠 uk_ai_rule_draft_scope 兜底，冲突由调用方幂等处理
    private static final String INSERT_CLAIM_SQL = """
            INSERT INTO ai_rule_draft
            (rule_id, condition_event_type, condition_device_id, status, created_at)
            VALUES (?, ?, ?, 'DRAFT', NOW())
            """;

    private static final String DELETE_CLAIM_SQL = """
            DELETE FROM ai_rule_draft
            WHERE condition_event_type = ?
              AND ((condition_device_id IS NULL AND ? IS NULL) OR condition_device_id = ?)
            """;

    private final JdbcTemplate jdbcTemplate;

    public AiRuleDraftRepository(@Qualifier("aiMysqlJdbcTemplate") ObjectProvider<JdbcTemplate> jdbcTemplateProvider) {
        this.jdbcTemplate = jdbcTemplateProvider.getIfAvailable();
    }

    /** DB 唯一键兜底是否可用（MySQL 持久化开启时为 true）。 */
    public boolean isEnabled() {
        return jdbcTemplate != null;
    }

    /**
     * 登记一条活跃草稿唯一键占位。
     *
     * <p>并发下若 (condition_event_type, condition_device_id) 已被占用，MySQL 触发唯一键冲突，
     * Spring 转换为 {@code DuplicateKeyException}，由调用方按幂等处理（回读既有草稿）。</p>
     */
    public void insertDraftClaim(String ruleId, String eventType, String deviceId) {
        if (jdbcTemplate == null) {
            return;
        }
        jdbcTemplate.update(INSERT_CLAIM_SQL, ruleId, eventType, deviceId);
    }

    /** 释放草稿唯一键占位（草稿离开 DRAFT 状态时调用，允许后续重新起草）。 */
    public void deleteDraftClaim(String eventType, String deviceId) {
        if (jdbcTemplate == null) {
            return;
        }
        jdbcTemplate.update(DELETE_CLAIM_SQL, eventType, deviceId, deviceId);
    }
}

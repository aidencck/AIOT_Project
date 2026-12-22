-- =============================================================================
-- Implements [P0-2][P0-3][P0-4][P0-5] AI 闭环幂等与重试上限约束
--
-- 1) ai_diagnosis_record: 唯一键 (event_id, scene_type)，阻断同事件+同场景重复诊断
--    （MySQL 允许多行 event_id 为 NULL，兼容无 event_id 的直连诊断）
-- 2) ai_feedback_record: 唯一键 (diagnosis_id, operator_id)，反馈幂等
--    （operator_id 为 NULL 时不受唯一键约束，由确定性 feedback_id 兜底）
-- 3) ai_case_materialization_task: 新增 status 列承载终态(DEAD)，阻断无限重排
--
-- 建唯一键前按 FK 依赖顺序清理历史重复行，避免迁移失败。
-- 风格对齐 V1_1_1/V1_1_10：先清理历史重复，再建约束。
-- =============================================================================

-- 1) 清理：引用“待删除重复诊断”的案例与反馈（保留 id 最小行）
DELETE c
FROM ai_case_library c
JOIN ai_feedback_record f ON c.source_feedback_id = f.feedback_id
JOIN ai_diagnosis_record d ON f.diagnosis_id = d.diagnosis_id
JOIN ai_diagnosis_record keep
  ON d.event_id = keep.event_id
 AND d.scene_type = keep.scene_type
 AND d.id > keep.id
WHERE d.event_id IS NOT NULL;

DELETE f
FROM ai_feedback_record f
JOIN ai_diagnosis_record d ON f.diagnosis_id = d.diagnosis_id
JOIN ai_diagnosis_record keep
  ON d.event_id = keep.event_id
 AND d.scene_type = keep.scene_type
 AND d.id > keep.id
WHERE d.event_id IS NOT NULL;

DELETE d
FROM ai_diagnosis_record d
JOIN ai_diagnosis_record keep
  ON d.event_id = keep.event_id
 AND d.scene_type = keep.scene_type
 AND d.id > keep.id
WHERE d.event_id IS NOT NULL;

ALTER TABLE ai_diagnosis_record
    ADD UNIQUE KEY uk_ai_diagnosis_record_event_scene (event_id, scene_type);

-- 2) 清理：引用“待删除重复反馈”的案例，再删重复反馈（保留 id 最小行）
DELETE c
FROM ai_case_library c
JOIN ai_feedback_record f ON c.source_feedback_id = f.feedback_id
JOIN ai_feedback_record keep
  ON f.diagnosis_id = keep.diagnosis_id
 AND f.operator_id = keep.operator_id
 AND f.id > keep.id
WHERE f.operator_id IS NOT NULL;

DELETE f
FROM ai_feedback_record f
JOIN ai_feedback_record keep
  ON f.diagnosis_id = keep.diagnosis_id
 AND f.operator_id = keep.operator_id
 AND f.id > keep.id
WHERE f.operator_id IS NOT NULL;

ALTER TABLE ai_feedback_record
    ADD UNIQUE KEY uk_ai_feedback_record_diag_operator (diagnosis_id, operator_id);

-- 3) 案例物化任务终态列（DEAD=重试达上限，不再重排）
ALTER TABLE ai_case_materialization_task
    ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'QUEUED';

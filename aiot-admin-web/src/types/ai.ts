// AI 诊断 / 反馈 / 案例检索 / 规则草稿 领域类型（AI-01 ~ AI-05）
// 契约源：aiot-common/src/main/java/com/aiot/common/dto/ai/*、aiot-rule-engine .../controller/AiDiagnosisController.java、AiRuleDraftController.java

// AI-02：发起 AI 设备诊断 POST /api/v1/ai/diagnosis
export interface AiDiagnosisRequest {
  deviceId: string;
  sceneType: string;
  eventId?: string;
}

export interface AiDiagnosisResponse {
  diagnosisId?: string;
  sceneType?: string;
  summary?: string;
  rootCauseCategory?: string;
  confidence?: number;
  evidence?: string[];
  recommendedActions?: string[];
  ruleDraftable?: boolean;
  riskLevel?: string;
  modelName?: string;
  promptVersion?: string;
  source?: string;
}

// AI-03：生成 AI 诊断报告（接收边缘诊断结果） POST /api/v1/ai/diagnosis/report
export interface AiEdgeDiagnosisReportRequest {
  deviceId: string;
  sceneType?: string;
  eventId?: string;
  diagnosis?: AiDiagnosisResponse;
}

// AI-04：提交诊断反馈 POST /api/v1/ai/feedback
export interface AiFeedbackRequest {
  diagnosisId: string;
  feedbackType: string;
  resolutionStatus: string;
  operatorId?: string;
  resolutionNote?: string;
}

export interface AiFeedbackResponse {
  accepted?: boolean;
  diagnosisId?: string;
  feedbackId?: string;
  feedbackSaved?: boolean;
  caseRequested?: boolean;
  caseSaved?: boolean;
  caseStatus?: string;
  caseId?: string;
  caseTaskId?: string;
  message?: string;
}

// AI-01：检索历史诊断案例 GET /api/v1/ai/cases/search
export interface AiCaseItem {
  caseId?: string;
  sceneType?: string;
  symptom?: string;
  rootCause?: string;
  resolution?: string;
  effectivenessScore?: number;
  sourceFeedbackId?: string;
  createdAt?: string;
}

// AI-05：生成 AI 规则草稿 POST /api/v1/ai/rule-drafts
export interface AiRuleDraftRequest {
  requirement: string;
  deviceId?: string;
  eventType?: string;
  actionType?: string;
  actionPayload?: string;
}

export interface AiRuleDraftResponse {
  ruleId?: string;
  conditionEventType?: string;
  conditionDeviceId?: string;
  actionType?: string;
  actionPayload?: string;
  status?: string;
}

import http from '@/api/http';
import type {
  AiCaseItem,
  AiDiagnosisRequest,
  AiDiagnosisResponse,
  AiEdgeDiagnosisReportRequest,
  AiFeedbackRequest,
  AiFeedbackResponse,
  AiRuleDraftRequest,
  AiRuleDraftResponse
} from '@/types/ai';

// AI-01：检索历史诊断案例 GET /api/v1/ai/cases/search?sceneType=&limit=
export function searchAiCases(sceneType: string, limit?: number) {
  return http.get<AiCaseItem[], AiCaseItem[]>('/api/v1/ai/cases/search', {
    params: limit != null ? { sceneType, limit } : { sceneType }
  });
}

// AI-02：发起 AI 设备诊断 POST /api/v1/ai/diagnosis
export function diagnoseDevice(data: AiDiagnosisRequest) {
  return http.post<AiDiagnosisResponse, AiDiagnosisResponse>('/api/v1/ai/diagnosis', data);
}

// AI-03：生成 AI 诊断报告（接收/回执边缘诊断结果） POST /api/v1/ai/diagnosis/report
export function reportAiDiagnosis(data: AiEdgeDiagnosisReportRequest) {
  return http.post<AiDiagnosisResponse, AiDiagnosisResponse>('/api/v1/ai/diagnosis/report', data);
}

// AI-04：提交诊断反馈 POST /api/v1/ai/feedback
export function submitAiFeedback(data: AiFeedbackRequest) {
  return http.post<AiFeedbackResponse, AiFeedbackResponse>('/api/v1/ai/feedback', data);
}

// AI-05：生成 AI 规则草稿 POST /api/v1/ai/rule-drafts
export function draftAiRuleDraft(data: AiRuleDraftRequest) {
  return http.post<AiRuleDraftResponse, AiRuleDraftResponse>('/api/v1/ai/rule-drafts', data);
}

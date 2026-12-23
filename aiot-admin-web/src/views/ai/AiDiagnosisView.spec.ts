import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mount, flushPromises } from '@vue/test-utils';
import type { DOMWrapper, VueWrapper } from '@vue/test-utils';
import AiDiagnosisView from './AiDiagnosisView.vue';
import {
  diagnoseDevice,
  draftAiRuleDraft,
  reportAiDiagnosis,
  searchAiCases,
  submitAiFeedback
} from '@/api/ai';
import type { AiCaseItem, AiDiagnosisResponse } from '@/types/ai';

// 隔离真实 HTTP：mock 掉 @/api/ai，避免触发 @/api/http → @/router 链路。
vi.mock('@/api/ai', () => ({
  searchAiCases: vi.fn(),
  diagnoseDevice: vi.fn(),
  reportAiDiagnosis: vi.fn(),
  submitAiFeedback: vi.fn(),
  draftAiRuleDraft: vi.fn()
}));

const caseItem: AiCaseItem = {
  caseId: 'case-1',
  sceneType: 'lighting',
  symptom: '灯不亮',
  rootCause: '电源断开',
  resolution: '复位电源',
  effectivenessScore: 0.9
};

const diagnosis: AiDiagnosisResponse = {
  diagnosisId: 'diag-1',
  summary: '电源异常',
  rootCauseCategory: 'POWER',
  confidence: 0.88,
  riskLevel: 'LOW',
  ruleDraftable: true,
  recommendedActions: ['检查电源']
};

function mountView(): VueWrapper {
  return mount(AiDiagnosisView);
}

function panelByTitle(wrapper: VueWrapper, title: string): DOMWrapper<Element> {
  const panel = wrapper.findAll('article.panel').find((item) => item.text().includes(title));
  expect(panel, `未找到面板：${title}`).toBeTruthy();
  return panel!;
}

function buttonByText(scope: DOMWrapper<Element>, text: string) {
  const button = scope.findAll('button').find((item) => item.text() === text);
  expect(button, `未找到按钮：${text}`).toBeTruthy();
  return button!;
}

describe('AiDiagnosisView AI 诊断工作台', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(searchAiCases).mockResolvedValue([caseItem]);
    vi.mocked(diagnoseDevice).mockResolvedValue(diagnosis);
    vi.mocked(reportAiDiagnosis).mockResolvedValue(diagnosis);
    vi.mocked(submitAiFeedback).mockResolvedValue({ accepted: true, feedbackId: 'fb-1', caseId: 'case-1' });
    vi.mocked(draftAiRuleDraft).mockResolvedValue({ ruleId: 'rule-1', status: 'DRAFT' });
  });

  // AI-01：检索历史诊断案例 GET /api/v1/ai/cases/search
  it('AI-01 案例检索：searchAiCases 收到 sceneType 与 limit 并渲染案例', async () => {
    const wrapper = mountView();
    const panel = panelByTitle(wrapper, '案例检索（AI-01）');
    await panel.find('input[placeholder="sceneType（必填）"]').setValue('lighting');

    await buttonByText(panel, '检索案例').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(searchAiCases).toHaveBeenCalledTimes(1);
    expect(searchAiCases).toHaveBeenCalledWith('lighting', 10);
    expect(wrapper.text()).toContain('灯不亮');
    expect(wrapper.text()).toContain('共 1 条案例');
  });

  // AI-02：发起 AI 设备诊断 POST /api/v1/ai/diagnosis
  it('AI-02 发起诊断：diagnoseDevice 收到请求并渲染诊断摘要', async () => {
    const wrapper = mountView();
    const panel = panelByTitle(wrapper, '发起诊断（AI-02）');
    await panel.find('input[placeholder="deviceId（必填）"]').setValue('dev-1');
    await panel.find('input[placeholder="sceneType（必填）"]').setValue('lighting');

    await buttonByText(panel, '发起诊断').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(diagnoseDevice).toHaveBeenCalledTimes(1);
    expect(diagnoseDevice).toHaveBeenCalledWith({
      deviceId: 'dev-1',
      sceneType: 'lighting',
      eventId: undefined
    });
    expect(wrapper.text()).toContain('摘要: 电源异常');
  });

  // AI-03：生成 AI 诊断报告 POST /api/v1/ai/diagnosis/report
  it('AI-03 生成诊断报告：reportAiDiagnosis 收到 deviceId', async () => {
    const wrapper = mountView();
    const panel = panelByTitle(wrapper, '生成诊断报告（AI-03）');
    await panel.find('input[placeholder="deviceId（必填）"]').setValue('dev-1');

    await buttonByText(panel, '生成诊断报告').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(reportAiDiagnosis).toHaveBeenCalledTimes(1);
    expect(reportAiDiagnosis).toHaveBeenCalledWith({
      deviceId: 'dev-1',
      sceneType: undefined,
      eventId: undefined,
      diagnosis: undefined
    });
    expect(wrapper.text()).toContain('诊断报告已生成');
  });

  // AI-04：提交诊断反馈 POST /api/v1/ai/feedback
  it('AI-04 提交反馈：submitAiFeedback 收到必填字段并渲染结果', async () => {
    const wrapper = mountView();
    const panel = panelByTitle(wrapper, '提交反馈（AI-04）');
    await panel.find('input[placeholder="diagnosisId（必填）"]').setValue('diag-1');
    await panel.find('input[placeholder="feedbackType（必填）"]').setValue('CONFIRM');
    await panel.find('input[placeholder="resolutionStatus（必填）"]').setValue('RESOLVED');

    await buttonByText(panel, '提交反馈').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(submitAiFeedback).toHaveBeenCalledTimes(1);
    expect(submitAiFeedback).toHaveBeenCalledWith({
      diagnosisId: 'diag-1',
      feedbackType: 'CONFIRM',
      resolutionStatus: 'RESOLVED',
      operatorId: undefined,
      resolutionNote: undefined
    });
    expect(wrapper.text()).toContain('feedbackId: fb-1');
  });

  // AI-05：生成 AI 规则草稿 POST /api/v1/ai/rule-drafts
  it('AI-05 生成规则草稿：draftAiRuleDraft 收到 requirement 并渲染草稿', async () => {
    const wrapper = mountView();
    const panel = panelByTitle(wrapper, '生成规则草稿（AI-05）');
    await panel.find('input[placeholder="requirement（必填，自然语言需求）"]').setValue('当温度>30 时开风扇');

    await buttonByText(panel, '生成规则草稿').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(draftAiRuleDraft).toHaveBeenCalledTimes(1);
    expect(draftAiRuleDraft).toHaveBeenCalledWith({
      requirement: '当温度>30 时开风扇',
      deviceId: undefined,
      eventType: undefined,
      actionType: undefined,
      actionPayload: undefined
    });
    expect(wrapper.text()).toContain('ruleId: rule-1');
  });
});

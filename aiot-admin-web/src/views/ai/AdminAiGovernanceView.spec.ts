import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { mount, flushPromises } from '@vue/test-utils';
import type { VueWrapper } from '@vue/test-utils';
import AdminAiGovernanceView from './AdminAiGovernanceView.vue';
import {
  getAiBusinessLiveFlow,
  getAiEvalReportByScene,
  getAiEvalReports,
  getAiPersistenceHistoryDetail,
  getAiPersistenceQuery,
  getAiPersistenceStatus,
  getRuleEngineBusinessLiveFlow,
  getRuleEnginePersistenceHistoryDetail,
  getRuleEnginePersistenceQuery
} from '@/api/admin';
import type { AiEvalReport, AiPersistenceHistoryDetail } from '@/types/admin';

// 隔离真实 HTTP：mock 掉 @/api/admin 与 @/api/ops，避免触发 @/api/http → @/router 链路。
vi.mock('@/api/admin', () => ({
  getAiEvalReports: vi.fn(),
  getAiBusinessLiveFlow: vi.fn(),
  getAiPersistenceQuery: vi.fn(),
  getAiEvalReportByScene: vi.fn(),
  getAiPersistenceStatus: vi.fn(),
  getRuleEnginePersistenceQuery: vi.fn(),
  getRuleEngineBusinessLiveFlow: vi.fn(),
  getAiPersistenceHistoryDetail: vi.fn(),
  getRuleEnginePersistenceHistoryDetail: vi.fn()
}));

vi.mock('@/api/ops', () => ({
  drainAiControlPlane: vi.fn()
}));

const sceneEval: AiEvalReport = {
  sceneType: 'lighting',
  reportPath: '/reports/lighting.json',
  exists: true,
  gatePassed: true,
  generatedAt: 1712345678000
};

const historyDetail: AiPersistenceHistoryDetail = {
  reportType: 'AI_EVAL',
  occurredAt: 1712345678000,
  reportPath: '/reports/lighting.json',
  exists: true,
  operator: 'admin',
  scene: 'lighting'
};

function mountView(): VueWrapper {
  const pinia = createPinia();
  setActivePinia(pinia);
  return mount(AdminAiGovernanceView, { global: { plugins: [pinia] } });
}

function buttonByText(wrapper: VueWrapper, text: string) {
  const button = wrapper.findAll('button').find((item) => item.text() === text);
  expect(button, `未找到按钮：${text}`).toBeTruthy();
  return button!;
}

describe('AdminAiGovernanceView AI 治理持久化', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.clearAllMocks();
    vi.mocked(getAiEvalReports).mockResolvedValue([]);
    vi.mocked(getAiBusinessLiveFlow).mockResolvedValue({});
    vi.mocked(getAiPersistenceQuery).mockResolvedValue({});
    vi.mocked(getAiEvalReportByScene).mockResolvedValue(sceneEval);
    vi.mocked(getAiPersistenceStatus).mockResolvedValue({ mode: 'FILE', cutoverReady: false });
    vi.mocked(getRuleEnginePersistenceQuery).mockResolvedValue({});
    vi.mocked(getRuleEngineBusinessLiveFlow).mockResolvedValue({ report: { ok: true } });
    vi.mocked(getAiPersistenceHistoryDetail).mockResolvedValue(historyDetail);
    vi.mocked(getRuleEnginePersistenceHistoryDetail).mockResolvedValue(historyDetail);
  });

  // OPS-19：指定场景 AI 评测回归门结果 GET /api/v1/admin/ai/evals/{sceneType}/regression-gate
  it('OPS-19 指定场景回归门：getAiEvalReportByScene 收到 sceneType 并渲染结果', async () => {
    const wrapper = mountView();
    await flushPromises();

    await wrapper.find('input[placeholder="sceneType（必填）"]').setValue('lighting');
    await buttonByText(wrapper, '查询回归门').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(getAiEvalReportByScene).toHaveBeenCalledTimes(1);
    expect(getAiEvalReportByScene).toHaveBeenCalledWith('lighting');
    expect(wrapper.text()).toContain('gatePassed: 通过');
  });

  // OPS-20：查看 AI 持久化状态 GET /api/v1/admin/ai/persistence/status
  it('OPS-20 持久化状态：getAiPersistenceStatus 被调用并渲染状态 JSON', async () => {
    const wrapper = mountView();
    await flushPromises();

    await buttonByText(wrapper, '查询状态').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(getAiPersistenceStatus).toHaveBeenCalledTimes(1);
    const statusArea = wrapper.find('textarea[placeholder="持久化状态"]');
    expect((statusArea.element as HTMLTextAreaElement).value).toContain('"mode": "FILE"');
  });

  // OPS-21：查询 AI 持久化数据 GET /api/v1/admin/ai/persistence/query
  it('OPS-21 查询持久化数据：getRuleEnginePersistenceQuery 被调用', async () => {
    const wrapper = mountView();
    await flushPromises();

    await buttonByText(wrapper, '查询数据').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(getRuleEnginePersistenceQuery).toHaveBeenCalledTimes(1);
  });

  // OPS-22：查看 AI 业务实时流 GET /api/v1/admin/ai/persistence/business-live-flow
  it('OPS-22 业务实时流：getRuleEngineBusinessLiveFlow 被调用并渲染结果', async () => {
    const wrapper = mountView();
    await flushPromises();

    await buttonByText(wrapper, '查询实时流').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(getRuleEngineBusinessLiveFlow).toHaveBeenCalledTimes(1);
    const flowArea = wrapper.find('textarea[placeholder="业务实时流状态"]');
    expect((flowArea.element as HTMLTextAreaElement).value).toContain('"ok": true');
  });

  // OPS-08：AI 持久化历史明细（admin-console 镜像）
  it('OPS-08 历史明细（镜像）：getAiPersistenceHistoryDetail 收到 reportType 与 occurredAt', async () => {
    const wrapper = mountView();
    await flushPromises();

    await wrapper.find('input[placeholder="reportType（必填）"]').setValue('AI_EVAL');
    await wrapper.find('input[placeholder="occurredAt（毫秒时间戳，必填）"]').setValue('1712345678000');
    await buttonByText(wrapper, '查询明细（OPS-08）').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(getAiPersistenceHistoryDetail).toHaveBeenCalledTimes(1);
    expect(getAiPersistenceHistoryDetail).toHaveBeenCalledWith('AI_EVAL', 1712345678000);
    expect(wrapper.text()).toContain('reportPath: /reports/lighting.json');
  });

  // OPS-23：AI 持久化历史明细（rule-engine 原端点）
  it('OPS-23 历史明细（原端点）：getRuleEnginePersistenceHistoryDetail 收到 reportType 与 occurredAt', async () => {
    const wrapper = mountView();
    await flushPromises();

    await wrapper.find('input[placeholder="reportType（必填）"]').setValue('AI_EVAL');
    await wrapper.find('input[placeholder="occurredAt（毫秒时间戳，必填）"]').setValue('1712345678000');
    await buttonByText(wrapper, '查询明细（OPS-23）').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(getRuleEnginePersistenceHistoryDetail).toHaveBeenCalledTimes(1);
    expect(getRuleEnginePersistenceHistoryDetail).toHaveBeenCalledWith('AI_EVAL', 1712345678000);
  });
});

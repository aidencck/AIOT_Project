import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { mount, flushPromises } from '@vue/test-utils';
import type { VueWrapper } from '@vue/test-utils';
import AdminDashboardView from './AdminDashboardView.vue';
import { getAdminConsoleOverview, getLatestClosure, getWorkbench } from '@/api/admin';
import { getDashboardOverview } from '@/api/ops';
import type {
  AdminLatestClosure,
  AdminOverview,
  AdminWorkbench
} from '@/types/admin';
import type { DashboardOverview } from '@/types/ops';

// 隔离真实 HTTP：mock 掉 @/api/admin 与 @/api/ops，避免触发 @/api/http → @/router 链路。
vi.mock('@/api/admin', () => ({
  getWorkbench: vi.fn(),
  getAdminConsoleOverview: vi.fn(),
  getLatestClosure: vi.fn()
}));

vi.mock('@/api/ops', () => ({
  getDashboardOverview: vi.fn()
}));

const overview: AdminOverview = {
  homeCount: 2,
  memberCount: 5,
  productCount: 3,
  deviceCount: 8,
  otaTaskCount: 4,
  todayAlarmCount: 1,
  pendingWorkOrderCount: 2,
  oneTimeResolveRate: 0.95,
  aiEvalReadyCount: 3,
  aiEvalPassedCount: 3,
  aiPersistenceReadMode: 'FILE'
};

const workbench: AdminWorkbench = {
  selectedHomeId: 'home-1',
  closureScore: 92,
  homes: [],
  members: [],
  products: [],
  devices: [],
  otaTasks: [],
  opsOverview: {},
  aiEvalReports: [],
  closureStages: [],
  overview
};

const latestClosure: AdminLatestClosure = {
  selectedHomeId: 'home-1',
  homes: [{}],
  members: [{}, {}],
  products: [{}],
  devices: [{ id: 'd-1' }, { id: 'd-2' }],
  otaTasks: [{ taskId: 't-1' }],
  aiEvalReports: [{ sceneType: 'lighting', exists: true, gatePassed: true }]
};

const opsOverview: DashboardOverview = {
  onlineDeviceCount: 6,
  offlineDeviceCount: 2,
  todayAlarmCount: 1,
  oneTimeResolveRate: 0.95
};

function mountView(): VueWrapper {
  const pinia = createPinia();
  setActivePinia(pinia);
  return mount(AdminDashboardView, { global: { plugins: [pinia] } });
}

describe('AdminDashboardView 控制台总览与闭环', () => {
  beforeEach(() => {
    localStorage.clear();
    setActivePinia(createPinia());
    vi.clearAllMocks();
    vi.mocked(getWorkbench).mockResolvedValue(workbench);
    vi.mocked(getDashboardOverview).mockResolvedValue(opsOverview);
    vi.mocked(getAdminConsoleOverview).mockResolvedValue(overview);
    vi.mocked(getLatestClosure).mockResolvedValue(latestClosure);
  });

  // OPS-02：查看控制台总览 GET /api/v1/admin-console/overview
  it('OPS-02 控制台总览：调用 getAdminConsoleOverview 并渲染总览指标', async () => {
    const wrapper = mountView();
    await flushPromises();
    await flushPromises();

    // 首次加载时无选中家庭，故以 undefined（无 homeId 过滤）调用。
    expect(getAdminConsoleOverview).toHaveBeenCalledWith(undefined);
    expect(wrapper.text()).toContain('控制台总览（OPS-02）');
    expect(wrapper.text()).toContain('OTA任务数');
    expect(wrapper.text()).toContain('待处理工单: 2');
    expect(wrapper.text()).toContain('读模式: FILE');
  });

  // OPS-04：查看最近闭环结果 GET /api/v1/admin-console/latest-closure
  it('OPS-04 最近闭环结果：调用 getLatestClosure 并渲染计数', async () => {
    const wrapper = mountView();
    await flushPromises();
    await flushPromises();

    expect(getLatestClosure).toHaveBeenCalledWith(undefined);
    expect(wrapper.text()).toContain('最近闭环结果（OPS-04）');
    expect(wrapper.text()).toContain('成员数: 2');
    expect(wrapper.text()).toContain('设备数: 2');
    expect(wrapper.text()).toContain('AI报告数: 1');
  });
});

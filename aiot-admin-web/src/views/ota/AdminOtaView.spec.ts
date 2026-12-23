import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { mount, flushPromises } from '@vue/test-utils';
import type { DOMWrapper, VueWrapper } from '@vue/test-utils';
import AdminOtaView from './AdminOtaView.vue';
import { getOtaPage } from '@/api/admin';
import {
  createFirmwarePackage,
  createOtaTask,
  getOtaTask,
  listFirmwarePackages,
  listOtaTasks
} from '@/api/ota';
import type { AdminOtaTaskRecord, PageResponse } from '@/types/admin';
import type { OtaUpgradeTaskResp } from '@/types/ota';

// 隔离真实 HTTP：mock 掉 @/api/admin 与 @/api/ota，避免触发 @/api/http → @/router 链路。
vi.mock('@/api/admin', () => ({
  getOtaPage: vi.fn()
}));

vi.mock('@/api/ota', () => ({
  cancelOtaTask: vi.fn(),
  createFirmwarePackage: vi.fn(),
  createOtaTask: vi.fn(),
  deleteFirmwarePackage: vi.fn(),
  getOtaTask: vi.fn(),
  listFirmwarePackages: vi.fn(),
  listOtaTasks: vi.fn()
}));

const TASK_ID = 'task-1';

const restTask: OtaUpgradeTaskResp = {
  taskId: TASK_ID,
  homeId: 'home-1',
  productKey: 'pk-1',
  packageId: 'pkg-1',
  targetVersion: '1.0.1',
  status: 1,
  successCount: 0,
  failedCount: 0,
  totalCount: 2
};

function emptyOtaPage(): PageResponse<AdminOtaTaskRecord> {
  return { total: 0, pageNo: 1, pageSize: 20, records: [] };
}

function mountView() {
  const pinia = createPinia();
  setActivePinia(pinia);
  return mount(AdminOtaView, { global: { plugins: [pinia] } });
}

// 按面板标题定位（同一 placeholder 在固件包与任务表单中重复，需限定作用域）。
function panelByTitle(wrapper: VueWrapper, title: string): DOMWrapper<Element> {
  const panel = wrapper.findAll('article.panel').find((item) => item.text().includes(title));
  expect(panel, `未找到面板：${title}`).toBeTruthy();
  return panel!;
}

function buttonByText(scope: DOMWrapper<Element> | VueWrapper, text: string) {
  const button = scope.findAll('button').find((item) => item.text() === text);
  expect(button, `未找到按钮：${text}`).toBeTruthy();
  return button!;
}

describe('AdminOtaView OTA 升级任务', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.clearAllMocks();
    vi.mocked(getOtaPage).mockResolvedValue(emptyOtaPage());
    vi.mocked(listFirmwarePackages).mockResolvedValue([]);
    vi.mocked(createFirmwarePackage).mockResolvedValue('pkg-new');
    vi.mocked(createOtaTask).mockResolvedValue('task-new');
    vi.mocked(listOtaTasks).mockResolvedValue([restTask]);
    vi.mocked(getOtaTask).mockResolvedValue(restTask);
  });

  // DEV-22：创建固件包 POST /api/v1/ota/firmware-packages
  it('DEV-22 创建固件包：createFirmwarePackage 收到表单载荷', async () => {
    const wrapper = mountView();
    await flushPromises();

    const pkgPanel = panelByTitle(wrapper, '固件包');
    await pkgPanel.find('input[placeholder="productKey（必填）"]').setValue('pk-1');
    await pkgPanel.find('input[placeholder="version（必填）"]').setValue('1.0.1');
    await pkgPanel.find('input[placeholder="downloadUrl（必填）"]').setValue('https://cdn/fw.bin');

    await buttonByText(pkgPanel, '创建固件包').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(createFirmwarePackage).toHaveBeenCalledTimes(1);
    expect(createFirmwarePackage).toHaveBeenCalledWith({
      productKey: 'pk-1',
      version: '1.0.1',
      downloadUrl: 'https://cdn/fw.bin',
      checksum: undefined,
      releaseNotes: undefined
    });
    expect(wrapper.text()).toContain('固件包创建成功：pkg-new');
  });

  // DEV-24：查看 OTA 升级任务列表 GET /api/v1/ota/tasks?homeId=
  it('DEV-24 OTA 任务列表：listOtaTasks 收到 homeId 并渲染任务', async () => {
    const wrapper = mountView();
    await flushPromises();

    const restPanel = panelByTitle(wrapper, 'REST 直连 OTA 升级任务');
    await restPanel.find('input[placeholder="homeId（可选过滤）"]').setValue('home-1');

    await buttonByText(restPanel, '任务列表（DEV-24）').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(listOtaTasks).toHaveBeenCalledTimes(1);
    expect(listOtaTasks).toHaveBeenCalledWith('home-1');
    expect(wrapper.text()).toContain('GET /api/v1/ota/tasks 共 1 条');
  });

  // DEV-25：创建 OTA 升级任务 POST /api/v1/ota/tasks
  it('DEV-25 创建 OTA 任务：createOtaTask 收到拆分后的 deviceIds', async () => {
    const wrapper = mountView();
    await flushPromises();

    const restPanel = panelByTitle(wrapper, 'REST 直连 OTA 升级任务');
    await restPanel.find('input[placeholder="homeId（必填）"]').setValue('home-1');
    await restPanel.find('input[placeholder="productKey（必填）"]').setValue('pk-1');
    await restPanel.find('input[placeholder="packageId（必填）"]').setValue('pkg-1');
    await restPanel
      .find('input[placeholder="deviceIds（逗号分隔，至少一个）"]')
      .setValue('dev-1, dev-2');

    await buttonByText(restPanel, '创建 OTA 任务').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(createOtaTask).toHaveBeenCalledTimes(1);
    expect(createOtaTask).toHaveBeenCalledWith({
      homeId: 'home-1',
      productKey: 'pk-1',
      packageId: 'pkg-1',
      deviceIds: ['dev-1', 'dev-2']
    });
    expect(wrapper.text()).toContain('OTA 任务创建成功：task-new');
  });

  // DEV-26：查看 OTA 任务详情 GET /api/v1/ota/tasks/{taskId}
  it('DEV-26 OTA 任务详情：以正确 taskId 调用 getOtaTask 并渲染详情', async () => {
    const wrapper = mountView();
    await flushPromises();

    const restPanel = panelByTitle(wrapper, 'REST 直连 OTA 升级任务');
    await buttonByText(restPanel, '任务列表（DEV-24）').trigger('click');
    await flushPromises();
    await flushPromises();

    await buttonByText(restPanel, '详情').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(getOtaTask).toHaveBeenCalledWith(TASK_ID);
    expect(wrapper.text()).toContain(`任务详情 · ${TASK_ID}`);
    expect(wrapper.text()).toContain('packageId: pkg-1');
  });
});

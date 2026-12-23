import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { mount, flushPromises } from '@vue/test-utils';
import type { VueWrapper } from '@vue/test-utils';
import AdminDevicesView from './AdminDevicesView.vue';
import {
  createDevice,
  deleteDevice,
  getDevice,
  getDevicePage,
  getDeviceRESTPage,
  getDeviceShadow,
  listDevicesByHomeId,
  updateDesiredShadow,
  updateDevice,
  updateReportedShadow
} from '@/api/admin';
import type {
  AdminDeviceDetail,
  AdminDeviceRecord,
  DeviceShadow,
  PageResponse
} from '@/types/admin';

// 隔离真实 HTTP：mock 掉 @/api/admin，避免触发 @/api/http → @/router 链路。
vi.mock('@/api/admin', () => ({
  getDevicePage: vi.fn(),
  getDevice: vi.fn(),
  updateDevice: vi.fn(),
  deleteDevice: vi.fn(),
  createDevice: vi.fn(),
  getDeviceShadow: vi.fn(),
  updateDesiredShadow: vi.fn(),
  updateReportedShadow: vi.fn(),
  listDevicesByHomeId: vi.fn(),
  getDeviceRESTPage: vi.fn()
}));

const DEVICE_ID = 'dev-1';

const deviceRecord: AdminDeviceRecord = {
  id: DEVICE_ID,
  deviceName: '客厅主灯',
  homeId: 'home-1',
  productKey: 'pk-1',
  status: 1,
  firmwareVersion: 'fw-1'
};

const deviceDetail: AdminDeviceDetail = {
  id: DEVICE_ID,
  deviceName: '客厅主灯',
  productKey: 'pk-detail-1',
  globalDeviceId: 'g-detail-1',
  deviceSn: 'sn-detail-1',
  authIdentity: 'ai-detail-1',
  homeId: 'home-1',
  roomId: 'room-detail-1',
  gatewayId: 'gw-detail-1',
  firmwareVersion: 'fw-detail-1',
  lastHeartbeatTime: '2026-01-01T00:00:00Z'
};

const deviceShadow: DeviceShadow = {
  reported: { power: 1, brightness: 80 },
  desired: { power: 0 },
  delta: { power: 0 },
  meta: { version: 7 }
};

function pageOf(records: AdminDeviceRecord[]): PageResponse<AdminDeviceRecord> {
  return { total: records.length, pageNo: 1, pageSize: 20, records };
}

// 打开详情：点击列表行的「详情」按钮（组件未暴露 defineExpose，只能走 DOM 驱动）。
async function openDetail(wrapper: VueWrapper) {
  const detailButton = wrapper
    .findAll('button')
    .find((button) => button.text() === '详情');
  expect(detailButton, '未找到「详情」按钮').toBeTruthy();
  await detailButton!.trigger('click');
  await flushPromises();
  await flushPromises();
}

function mountView() {
  const pinia = createPinia();
  setActivePinia(pinia);
  return mount(AdminDevicesView, { global: { plugins: [pinia] } });
}

describe('AdminDevicesView 设备详情页', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.clearAllMocks();
    // 默认桩：列表返回一条设备，详情返回样例设备。
    vi.mocked(getDevicePage).mockResolvedValue(pageOf([deviceRecord]));
    vi.mocked(getDevice).mockResolvedValue(deviceDetail);
    vi.mocked(getDeviceShadow).mockResolvedValue(deviceShadow);
    vi.mocked(updateDevice).mockResolvedValue(undefined);
    vi.mocked(updateDesiredShadow).mockResolvedValue(undefined);
    vi.mocked(updateReportedShadow).mockResolvedValue(undefined);
    vi.mocked(listDevicesByHomeId).mockResolvedValue([deviceRecord]);
    vi.mocked(getDeviceRESTPage).mockResolvedValue(pageOf([deviceRecord]));
    vi.mocked(createDevice).mockResolvedValue(deviceRecord);
    vi.mocked(deleteDevice).mockResolvedValue(undefined);
  });

  // DEV-15：查看设备详情 GET /api/v1/devices/{deviceId}
  it('DEV-15 查看设备详情：以正确 deviceId 调用 getDevice 并渲染详情字段', async () => {
    const wrapper = mountView();
    await flushPromises();

    await openDetail(wrapper);

    expect(getDevice).toHaveBeenCalledWith(DEVICE_ID);

    // 详情面板标题与只读字段反映返回结果
    expect(wrapper.text()).toContain('设备详情');
    const readonlyValues = wrapper
      .findAll('input')
      .map((input) => (input.element as HTMLInputElement).value);
    expect(readonlyValues).toContain('g-detail-1');
    expect(readonlyValues).toContain('sn-detail-1');
    expect(readonlyValues).toContain('fw-detail-1');
  });

  // DEV-16：更新设备属性 PUT /api/v1/devices/{deviceId}
  it('DEV-16 更新设备属性：提交后 updateDevice 收到编辑后的 payload', async () => {
    const wrapper = mountView();
    await flushPromises();
    await openDetail(wrapper);

    const nameInput = wrapper.find('input[placeholder="deviceName"]');
    expect(nameInput.exists(), '未找到 deviceName 编辑输入').toBe(true);
    await nameInput.setValue('  卧室吸顶灯  ');

    const saveButton = wrapper
      .findAll('button')
      .find((button) => button.text() === '保存设备属性');
    expect(saveButton, '未找到「保存设备属性」按钮').toBeTruthy();
    await saveButton!.trigger('click');
    await flushPromises();
    await flushPromises();

    expect(updateDevice).toHaveBeenCalledTimes(1);
    expect(updateDevice).toHaveBeenCalledWith(DEVICE_ID, {
      deviceName: '卧室吸顶灯',
      globalDeviceId: 'g-detail-1',
      deviceSn: 'sn-detail-1',
      authIdentity: 'ai-detail-1',
      roomId: 'room-detail-1',
      gatewayId: 'gw-detail-1',
      firmwareVersion: 'fw-detail-1'
    });
    expect(wrapper.text()).toContain('设备属性更新成功');
  });

  // DEV-18：查看设备影子 GET /api/v1/devices/{deviceId}/shadow
  it('DEV-18 查看设备影子：以正确 deviceId 调用 getDeviceShadow 并渲染 reported/desired', async () => {
    const wrapper = mountView();
    await flushPromises();

    await openDetail(wrapper);

    expect(getDeviceShadow).toHaveBeenCalledWith(DEVICE_ID);

    const desiredArea = wrapper.find('textarea[placeholder="desired（期望态）"]');
    const reportedArea = wrapper.find('textarea[placeholder="reported（上报态）"]');
    expect(desiredArea.exists()).toBe(true);
    expect(reportedArea.exists()).toBe(true);
    expect((desiredArea.element as HTMLTextAreaElement).value).toBe(
      JSON.stringify(deviceShadow.desired, null, 2)
    );
    expect((reportedArea.element as HTMLTextAreaElement).value).toBe(
      JSON.stringify(deviceShadow.reported, null, 2)
    );
  });

  // DEV-19：设置设备影子期望态 POST /api/v1/devices/{deviceId}/shadow/desired
  it('DEV-19 设置期望态：updateDesiredShadow 收到解析后的 desired 对象', async () => {
    const wrapper = mountView();
    await flushPromises();
    await openDetail(wrapper);

    const desiredInput = wrapper.find('textarea[placeholder^="期望态 JSON 对象"]');
    expect(desiredInput.exists(), '未找到期望态输入框').toBe(true);
    await desiredInput.setValue('{"power":1,"speed":60}');

    const submitButton = wrapper
      .findAll('button')
      .find((button) => button.text() === '设置期望态');
    expect(submitButton, '未找到「设置期望态」按钮').toBeTruthy();
    await submitButton!.trigger('click');
    await flushPromises();
    await flushPromises();

    // 组件未传 expectedVersion，故仅校验 (deviceId, desired)。
    expect(updateDesiredShadow).toHaveBeenCalledTimes(1);
    expect(updateDesiredShadow).toHaveBeenCalledWith(DEVICE_ID, {
      power: 1,
      speed: 60
    });
    // 提交成功后清空输入框
    expect((desiredInput.element as HTMLTextAreaElement).value).toBe('');
  });

  // DEV-20：回写设备影子上报态 POST /api/v1/devices/{deviceId}/shadow/reported
  it('DEV-20 回写上报态：updateReportedShadow 收到解析后的 reported 对象', async () => {
    const wrapper = mountView();
    await flushPromises();
    await openDetail(wrapper);

    const reportedInput = wrapper.find('textarea[placeholder^="上报态 JSON 对象"]');
    expect(reportedInput.exists(), '未找到上报态输入框').toBe(true);
    await reportedInput.setValue('{"power":1,"brightness":80}');

    const submitButton = wrapper
      .findAll('button')
      .find((button) => button.text() === '回写上报态');
    expect(submitButton, '未找到「回写上报态」按钮').toBeTruthy();
    await submitButton!.trigger('click');
    await flushPromises();
    await flushPromises();

    expect(updateReportedShadow).toHaveBeenCalledTimes(1);
    expect(updateReportedShadow).toHaveBeenCalledWith(DEVICE_ID, {
      power: 1,
      brightness: 80
    });
    expect((reportedInput.element as HTMLTextAreaElement).value).toBe('');
  });

  // DEV-12：查看全量设备列表 GET /api/v1/devices?homeId=
  it('DEV-12 全量设备列表：listDevicesByHomeId 收到 homeId 并渲染列表', async () => {
    const wrapper = mountView();
    await flushPromises();

    const homeInput = wrapper.find('input[placeholder="homeId（全量列表必填）"]');
    expect(homeInput.exists(), '未找到全量列表 homeId 输入').toBe(true);
    await homeInput.setValue('home-1');

    const button = wrapper.findAll('button').find((item) => item.text() === '全量列表（DEV-12）');
    expect(button, '未找到「全量列表（DEV-12）」按钮').toBeTruthy();
    await button!.trigger('click');
    await flushPromises();
    await flushPromises();

    expect(listDevicesByHomeId).toHaveBeenCalledTimes(1);
    expect(listDevicesByHomeId).toHaveBeenCalledWith('home-1');
    expect(wrapper.text()).toContain('GET /api/v1/devices 共 1 条');
  });

  // DEV-14：分页查询设备 GET /api/v1/devices/page
  it('DEV-14 分页查询设备：getDeviceRESTPage 收到 homeId 与分页参数', async () => {
    const wrapper = mountView();
    await flushPromises();

    const homeInput = wrapper.find('input[placeholder="homeId（全量列表必填）"]');
    await homeInput.setValue('home-1');

    const button = wrapper.findAll('button').find((item) => item.text() === '分页查询（DEV-14）');
    expect(button, '未找到「分页查询（DEV-14）」按钮').toBeTruthy();
    await button!.trigger('click');
    await flushPromises();
    await flushPromises();

    expect(getDeviceRESTPage).toHaveBeenCalledTimes(1);
    expect(getDeviceRESTPage).toHaveBeenCalledWith(
      expect.objectContaining({ homeId: 'home-1', pageNo: 1, pageSize: 20 })
    );
    expect(wrapper.text()).toContain('GET /api/v1/devices/page total=1');
  });
});

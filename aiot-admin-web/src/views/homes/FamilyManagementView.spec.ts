import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mount, flushPromises } from '@vue/test-utils';
import type { VueWrapper } from '@vue/test-utils';
import FamilyManagementView from './FamilyManagementView.vue';
import { checkHomePermission, getHome, getHomeMembers, getHomes } from '@/api/homes';
import type { HomeResp } from '@/types/homes';

// 隔离真实 HTTP：mock 掉 @/api/homes，避免触发 @/api/http → @/router 链路。
vi.mock('@/api/homes', () => ({
  getHomes: vi.fn(),
  getHome: vi.fn(),
  getHomeMembers: vi.fn(),
  checkHomePermission: vi.fn(),
  createHome: vi.fn(),
  deleteHome: vi.fn(),
  updateHome: vi.fn(),
  addHomeMember: vi.fn(),
  removeHomeMember: vi.fn(),
  updateHomeMemberRole: vi.fn()
}));

const HOME_ID = 'home-1';

const homeRecord: HomeResp = {
  id: HOME_ID,
  name: '默认家庭',
  location: '上海',
  role: 1
};

function mountView() {
  return mount(FamilyManagementView);
}

function buttonByText(wrapper: VueWrapper, text: string) {
  const button = wrapper.findAll('button').find((item) => item.text() === text);
  expect(button, `未找到按钮：${text}`).toBeTruthy();
  return button!;
}

describe('FamilyManagementView 家庭详情与权限校验', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(getHomes).mockResolvedValue([homeRecord]);
    vi.mocked(getHomeMembers).mockResolvedValue([]);
    vi.mocked(getHome).mockResolvedValue(homeRecord);
    vi.mocked(checkHomePermission).mockResolvedValue(true);
  });

  // HOME-03：查看家庭详情 GET /api/v1/homes/{homeId}
  it('HOME-03 家庭详情：以正确 homeId 调用 getHome 并渲染详情', async () => {
    const wrapper = mountView();
    await flushPromises();

    await buttonByText(wrapper, '详情').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(getHome).toHaveBeenCalledWith(HOME_ID);
    expect(wrapper.text()).toContain('家庭详情 · 默认家庭');
    const readonlyValues = wrapper
      .findAll('input')
      .map((input) => (input.element as HTMLInputElement).value);
    expect(readonlyValues).toContain('上海');
  });

  // HOME-10：校验用户对家庭的权限 GET /api/v1/homes/{homeId}/permission/check
  it('HOME-10 权限校验：checkHomePermission 收到 homeId 与 minRole', async () => {
    const wrapper = mountView();
    await flushPromises();

    const permPanel = wrapper
      .findAll('article.panel')
      .find((item) => item.text().includes('家庭权限校验'));
    expect(permPanel, '未找到家庭权限校验面板').toBeTruthy();
    await permPanel!.find('input[placeholder="homeId（必填）"]').setValue('home-1');
    await permPanel!.find('select').setValue('2');

    await permPanel!.findAll('button').find((item) => item.text() === '校验权限')!.trigger('click');
    await flushPromises();
    await flushPromises();

    expect(checkHomePermission).toHaveBeenCalledTimes(1);
    expect(checkHomePermission).toHaveBeenCalledWith('home-1', 2);
    expect(wrapper.text()).toContain('权限校验通过');
    expect(wrapper.text()).toContain('校验结果: 有权限');
  });
});

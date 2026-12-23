import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { mount, flushPromises } from '@vue/test-utils';
import type { VueWrapper } from '@vue/test-utils';
import AccountProfileView from './AccountProfileView.vue';
import {
  changeMyPassword,
  deactivateMyAccount,
  getMyProfile,
  updateMyProfile
} from '@/api/auth';
import type { UserProfileResp } from '@/types/auth';

// 隔离真实 HTTP：mock 掉 @/api/auth，避免触发 @/api/http → @/router 链路。
vi.mock('@/api/auth', () => ({
  getMyProfile: vi.fn(),
  updateMyProfile: vi.fn(),
  changeMyPassword: vi.fn(),
  deactivateMyAccount: vi.fn()
}));

const { pushMock } = vi.hoisted(() => ({ pushMock: vi.fn() }));

// 视图内 useRouter() 仅用于注销后跳转登录页，注入最小桩即可。
vi.mock('vue-router', () => ({
  useRouter: () => ({ push: pushMock })
}));

const profile: UserProfileResp = {
  userId: 'u-1',
  globalUserId: 'g-1',
  phone: '13800000000',
  nickname: '张三'
};

function mountView(): VueWrapper {
  const pinia = createPinia();
  setActivePinia(pinia);
  return mount(AccountProfileView, { global: { plugins: [pinia] } });
}

function buttonByText(wrapper: VueWrapper, text: string) {
  const button = wrapper.findAll('button').find((item) => item.text() === text);
  expect(button, `未找到按钮：${text}`).toBeTruthy();
  return button!;
}

describe('AccountProfileView 个人资料', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.clearAllMocks();
    vi.mocked(getMyProfile).mockResolvedValue(profile);
    vi.mocked(updateMyProfile).mockResolvedValue(undefined);
    vi.mocked(changeMyPassword).mockResolvedValue(undefined);
    vi.mocked(deactivateMyAccount).mockResolvedValue(undefined);
  });

  // ACC-03：查看当前用户资料 GET /api/v1/users/me
  it('ACC-03 查看资料：调用 getMyProfile 并渲染昵称/手机号', async () => {
    const wrapper = mountView();
    await flushPromises();

    expect(getMyProfile).toHaveBeenCalledTimes(1);
    expect(wrapper.text()).toContain('昵称: 张三');
    expect(wrapper.text()).toContain('手机号: 13800000000');
  });

  // ACC-04：更新当前用户资料 PUT /api/v1/users/me
  it('ACC-04 更新资料：updateMyProfile 收到昵称与手机号', async () => {
    const wrapper = mountView();
    await flushPromises();

    await wrapper.find('input[placeholder="昵称"]').setValue('李四');

    await buttonByText(wrapper, '保存资料').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(updateMyProfile).toHaveBeenCalledTimes(1);
    expect(updateMyProfile).toHaveBeenCalledWith({ nickname: '李四', phone: '13800000000' });
    expect(wrapper.text()).toContain('资料更新成功');
  });

  // ACC-06：修改当前用户密码 PUT /api/v1/users/me/password
  it('ACC-06 修改密码：changeMyPassword 收到原密码与新密码', async () => {
    const wrapper = mountView();
    await flushPromises();

    await wrapper.find('input[placeholder="原密码"]').setValue('old-pass');
    await wrapper.find('input[placeholder="新密码"]').setValue('new-pass');

    await buttonByText(wrapper, '修改密码').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(changeMyPassword).toHaveBeenCalledTimes(1);
    expect(changeMyPassword).toHaveBeenCalledWith({ oldPassword: 'old-pass', newPassword: 'new-pass' });
    expect(wrapper.text()).toContain('密码修改成功');
  });

  // ACC-05：注销当前用户账号 DELETE /api/v1/users/me
  it('ACC-05 注销账号：deactivateMyAccount 被调用并跳转登录页', async () => {
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(true);
    const wrapper = mountView();
    await flushPromises();

    await buttonByText(wrapper, '注销当前账号').trigger('click');
    await flushPromises();
    await flushPromises();

    expect(confirmSpy).toHaveBeenCalled();
    expect(deactivateMyAccount).toHaveBeenCalledTimes(1);
    expect(pushMock).toHaveBeenCalledWith('/auth/login');
    confirmSpy.mockRestore();
  });
});

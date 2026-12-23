import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { mount, flushPromises } from '@vue/test-utils';
import type { VueWrapper } from '@vue/test-utils';
import TenantManagementView from './TenantManagementView.vue';
import { getTenantBilling, getTenants, selfServiceCreateTenant } from '@/api/tenants';
import type { TenantBillingResp, TenantResp } from '@/types/tenants';

// 隔离真实 HTTP：mock 掉 @/api/tenants，避免触发 @/api/http → @/router 链路。
vi.mock('@/api/tenants', () => ({
  getTenants: vi.fn(),
  getTenant: vi.fn(),
  getTenantMembers: vi.fn(),
  getTenantBilling: vi.fn(),
  selfServiceCreateTenant: vi.fn(),
  createTenant: vi.fn(),
  updateTenant: vi.fn(),
  deleteTenant: vi.fn(),
  switchTenant: vi.fn(),
  addTenantMember: vi.fn(),
  removeTenantMember: vi.fn(),
  updateTenantMemberRole: vi.fn()
}));

const tenantRecord: TenantResp = {
  id: 'tenant-1',
  name: '示例租户',
  status: 1,
  createTime: '2026-01-01 00:00:00'
};

const billingRecord: TenantBillingResp = {
  tenantId: 'tenant-1',
  period: '2026-12',
  currency: 'CNY',
  totalAmount: 42.5,
  items: [
    { metricKey: 'ai_diagnosis_calls', quantity: 100, unitPrice: 0.3, amount: 30 },
    { metricKey: 'device_messages', quantity: 500, unitPrice: 0.025, amount: 12.5 }
  ]
};

function mountView(): VueWrapper {
  const pinia = createPinia();
  setActivePinia(pinia);
  return mount(TenantManagementView, { global: { plugins: [pinia] } });
}

describe('TenantManagementView 租户自助开通', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.clearAllMocks();
    vi.mocked(getTenants).mockResolvedValue([tenantRecord]);
    vi.mocked(selfServiceCreateTenant).mockResolvedValue('tenant-new');
  });

  // ACC-17：租户自助开通 POST /api/v1/tenants/self-service
  it('ACC-17 租户自助开通：selfServiceCreateTenant 收到租户名称', async () => {
    const wrapper = mountView();
    await flushPromises();

    // 新建租户面板中含 2 个「租户名称（必填）」输入：索引 0 为平台管理员建租户，索引 1 为自助开通。
    const nameInputs = wrapper.findAll('input[placeholder="租户名称（必填）"]');
    expect(nameInputs.length, '未找到租户名称输入').toBeGreaterThanOrEqual(2);
    await nameInputs[1].setValue(' 自助租户 ');

    const button = wrapper.findAll('button').find((item) => item.text() === '自助开通');
    expect(button, '未找到「自助开通」按钮').toBeTruthy();
    await button!.trigger('click');
    await flushPromises();
    await flushPromises();

    expect(selfServiceCreateTenant).toHaveBeenCalledTimes(1);
    expect(selfServiceCreateTenant).toHaveBeenCalledWith({ name: '自助租户' });
    expect(wrapper.text()).toContain('租户自助开通成功：tenant-new');
  });
});

describe('TenantManagementView 用量与账单', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.clearAllMocks();
    vi.mocked(getTenants).mockResolvedValue([tenantRecord]);
    vi.mocked(getTenantBilling).mockResolvedValue(billingRecord);
  });

  // 商业化计费/用量：GET /api/v1/tenants/{tenantId}/billing?period=YYYY-MM
  it('查询成功：渲染账单明细行与合计', async () => {
    const wrapper = mountView();
    await flushPromises();

    await wrapper.find('input[placeholder="租户ID（查询账单）"]').setValue('tenant-1');
    await wrapper.find('input[placeholder="账期（YYYY-MM）"]').setValue('2026-12');

    const button = wrapper.findAll('button').find((item) => item.text() === '查询账单');
    expect(button, '未找到「查询账单」按钮').toBeTruthy();
    await button!.trigger('click');
    await flushPromises();

    expect(getTenantBilling).toHaveBeenCalledWith('tenant-1', '2026-12');
    const text = wrapper.text();
    expect(text).toContain('ai_diagnosis_calls');
    expect(text).toContain('device_messages');
    expect(text).toContain('账期 2026-12');
    expect(text).toContain('合计 42.5');
  });

  it('查询失败：展示错误信息', async () => {
    vi.mocked(getTenantBilling).mockRejectedValue({
      response: { data: { message: '租户不存在' } }
    });
    const wrapper = mountView();
    await flushPromises();

    await wrapper.find('input[placeholder="租户ID（查询账单）"]').setValue('missing');

    const button = wrapper.findAll('button').find((item) => item.text() === '查询账单');
    expect(button, '未找到「查询账单」按钮').toBeTruthy();
    await button!.trigger('click');
    await flushPromises();

    expect(getTenantBilling).toHaveBeenCalledWith('missing', expect.any(String));
    expect(wrapper.text()).toContain('租户不存在');
  });
});

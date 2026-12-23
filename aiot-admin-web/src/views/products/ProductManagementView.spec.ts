import { beforeEach, describe, expect, it, vi } from 'vitest';
import { mount, flushPromises } from '@vue/test-utils';
import type { VueWrapper } from '@vue/test-utils';
import ProductManagementView from './ProductManagementView.vue';
import {
  createProduct,
  deleteProduct,
  getProduct,
  getProducts,
  updateProductThingModel
} from '@/api/products';
import type { ProductResp } from '@/types/products';

// 隔离真实 HTTP：mock 掉 @/api/products，避免触发 @/api/http → @/router 链路。
vi.mock('@/api/products', () => ({
  getProducts: vi.fn(),
  getProduct: vi.fn(),
  createProduct: vi.fn(),
  deleteProduct: vi.fn(),
  updateProductThingModel: vi.fn()
}));

const PRODUCT_KEY = 'pk-1';

const productRecord: ProductResp = {
  id: 'prod-1',
  productKey: PRODUCT_KEY,
  name: '智能空压机',
  description: '示例产品',
  nodeType: 1,
  deviceModelKey: 'dmk-1',
  thingModelJson: '{"properties":[]}'
};

async function openDetail(wrapper: VueWrapper) {
  const detailButton = wrapper.findAll('button').find((button) => button.text() === '详情');
  expect(detailButton, '未找到「详情」按钮').toBeTruthy();
  await detailButton!.trigger('click');
  await flushPromises();
  await flushPromises();
}

function mountView() {
  return mount(ProductManagementView);
}

describe('ProductManagementView 产品详情与物模型', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(getProducts).mockResolvedValue([productRecord]);
    vi.mocked(getProduct).mockResolvedValue(productRecord);
    vi.mocked(createProduct).mockResolvedValue(PRODUCT_KEY);
    vi.mocked(deleteProduct).mockResolvedValue(undefined);
    vi.mocked(updateProductThingModel).mockResolvedValue(undefined);
  });

  // DEV-09：查看产品详情 GET /api/v1/products/{productKey}
  it('DEV-09 查看产品详情：以正确 productKey 调用 getProduct 并渲染详情', async () => {
    const wrapper = mountView();
    await flushPromises();

    await openDetail(wrapper);

    expect(getProduct).toHaveBeenCalledWith(PRODUCT_KEY);
    expect(wrapper.text()).toContain('产品详情');
    const readonlyValues = wrapper.findAll('input').map((input) => (input.element as HTMLInputElement).value);
    expect(readonlyValues).toContain('pk-1');
    expect(readonlyValues).toContain('智能空压机');
    expect(readonlyValues).toContain('dmk-1');
  });

  // DEV-11：更新产品物模型(TSL) PUT /api/v1/products/{productKey}/thing-model
  it('DEV-11 更新物模型：updateProductThingModel 收到 productKey 与 JSON 载荷', async () => {
    const wrapper = mountView();
    await flushPromises();
    await openDetail(wrapper);

    const textarea = wrapper.find('textarea[placeholder="thingModelJson（更新 TSL 物模型 JSON）"]');
    expect(textarea.exists(), '未找到物模型更新输入框').toBe(true);
    await textarea.setValue('{"properties":[{"name":"power"}]}');

    const submit = wrapper.findAll('button').find((button) => button.text() === '更新物模型');
    expect(submit, '未找到「更新物模型」按钮').toBeTruthy();
    await submit!.trigger('click');
    await flushPromises();
    await flushPromises();

    expect(updateProductThingModel).toHaveBeenCalledTimes(1);
    expect(updateProductThingModel).toHaveBeenCalledWith(PRODUCT_KEY, {
      thingModelJson: '{"properties":[{"name":"power"}]}'
    });
    expect(wrapper.text()).toContain('物模型更新成功');
  });
});

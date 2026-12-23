<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue';
import {
  createDevice,
  deleteDevice,
  getDevice,
  getDevicePage,
  getDeviceRESTPage,
  getDeviceShadow,
  listDevicesByHomeId,
  updateDevice,
  updateDesiredShadow,
  updateReportedShadow
} from '@/api/admin';
import { useAuthStore } from '@/stores/auth';
import { getErrorMessage } from '@/utils/error';
import type {
  PageResponse,
  AdminDeviceDetail,
  AdminDeviceRecord,
  DeviceShadow,
  DeviceUpdateReq
} from '@/types/admin';

const authStore = useAuthStore();
const loading = ref(false);
const submitting = ref(false);
const deletingId = ref('');
const message = ref('');
const messageType = ref<'success' | 'error'>('success');
const page = ref<PageResponse<AdminDeviceRecord>>({
  total: 0,
  pageNo: 1,
  pageSize: 20,
  records: []
});

const query = reactive({
  productKey: '',
  status: '',
  pageNo: 1,
  pageSize: 20
});

const createForm = reactive({
  deviceName: '',
  productKey: '',
  homeId: authStore.selectedHomeId,
  deviceSn: '',
  authIdentity: '',
  globalDeviceId: '',
  roomId: '',
  gatewayId: '',
  firmwareVersion: ''
});

// 设备详情 / 编辑 / 影子面板状态
const detailId = ref('');
const detailLoading = ref(false);
const detail = ref<AdminDeviceDetail | null>(null);
const editForm = reactive<DeviceUpdateReq>({
  deviceName: '',
  globalDeviceId: '',
  deviceSn: '',
  authIdentity: '',
  roomId: '',
  gatewayId: '',
  firmwareVersion: ''
});
const savingEdit = ref(false);
const shadow = ref<DeviceShadow | null>(null);
const shadowLoading = ref(false);
const desiredJson = ref('');
const savingDesired = ref(false);
const reportedJson = ref('');
const savingReported = ref(false);

// DEV-12：全量设备列表（GET /api/v1/devices?homeId=）
const restHomeId = ref(authStore.selectedHomeId);
const restList = ref<AdminDeviceRecord[]>([]);
const restListLoading = ref(false);

// DEV-14：分页查询设备（GET /api/v1/devices/page）
const restQuery = reactive({
  productKey: '',
  status: '',
  pageNo: 1,
  pageSize: 20
});
const restPage = ref<PageResponse<AdminDeviceRecord>>({
  total: 0,
  pageNo: 1,
  pageSize: 20,
  records: []
});
const restPageLoading = ref(false);

function setMessage(text: string, type: 'success' | 'error' = 'success') {
  message.value = text;
  messageType.value = type;
}

async function loadDevices() {
  loading.value = true;
  try {
    page.value = await getDevicePage({
      homeId: authStore.selectedHomeId || undefined,
      productKey: query.productKey || undefined,
      status: query.status || undefined,
      pageNo: query.pageNo,
      pageSize: query.pageSize
    });
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    loading.value = false;
  }
}

async function submitDevice() {
  if (!createForm.deviceName.trim()) {
    setMessage('设备名称不能为空', 'error');
    return;
  }
  if (!createForm.productKey.trim()) {
    setMessage('productKey 不能为空', 'error');
    return;
  }
  if (!createForm.homeId.trim()) {
    setMessage('homeId 不能为空', 'error');
    return;
  }
  submitting.value = true;
  try {
    await createDevice({
      deviceName: createForm.deviceName.trim(),
      productKey: createForm.productKey.trim(),
      homeId: createForm.homeId.trim(),
      deviceSn: createForm.deviceSn.trim() || undefined,
      authIdentity: createForm.authIdentity.trim() || undefined,
      globalDeviceId: createForm.globalDeviceId.trim() || undefined,
      roomId: createForm.roomId.trim() || undefined,
      gatewayId: createForm.gatewayId.trim() || undefined,
      firmwareVersion: createForm.firmwareVersion.trim() || undefined
    });
    setMessage('设备纳管成功', 'success');
    createForm.deviceName = '';
    createForm.productKey = '';
    createForm.deviceSn = '';
    createForm.authIdentity = '';
    createForm.globalDeviceId = '';
    createForm.roomId = '';
    createForm.gatewayId = '';
    createForm.firmwareVersion = '';
    await loadDevices();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    submitting.value = false;
  }
}

async function removeDevice(deviceId: string) {
  if (!window.confirm(`确定删除设备「${deviceId}」吗？`)) return;
  deletingId.value = deviceId;
  try {
    await deleteDevice(deviceId);
    setMessage('设备删除成功', 'success');
    if (detailId.value === deviceId) closeDetail();
    await loadDevices();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    deletingId.value = '';
  }
}

// Implements [DEV-15]：查看设备详情，GET /api/v1/devices/{deviceId}
async function openDetail(deviceId: string) {
  detailId.value = deviceId;
  detailLoading.value = true;
  try {
    const resp = await getDevice(deviceId);
    detail.value = resp;
    // 同步填充编辑表单，供 DEV-16 更新设备属性
    editForm.deviceName = resp.deviceName ?? '';
    editForm.globalDeviceId = resp.globalDeviceId ?? '';
    editForm.deviceSn = resp.deviceSn ?? '';
    editForm.authIdentity = resp.authIdentity ?? '';
    editForm.roomId = resp.roomId ?? '';
    editForm.gatewayId = resp.gatewayId ?? '';
    editForm.firmwareVersion = resp.firmwareVersion ?? '';
    await loadShadow();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    detailLoading.value = false;
  }
}

function closeDetail() {
  detailId.value = '';
  detail.value = null;
  shadow.value = null;
  desiredJson.value = '';
  reportedJson.value = '';
}

// Implements [DEV-16]：更新设备属性，PUT /api/v1/devices/{deviceId}
async function submitEdit() {
  if (!detailId.value) return;
  savingEdit.value = true;
  try {
    await updateDevice(detailId.value, {
      deviceName: editForm.deviceName?.trim() || undefined,
      globalDeviceId: editForm.globalDeviceId?.trim() || undefined,
      deviceSn: editForm.deviceSn?.trim() || undefined,
      authIdentity: editForm.authIdentity?.trim() || undefined,
      roomId: editForm.roomId?.trim() || undefined,
      gatewayId: editForm.gatewayId?.trim() || undefined,
      firmwareVersion: editForm.firmwareVersion?.trim() || undefined
    });
    setMessage('设备属性更新成功', 'success');
    await openDetail(detailId.value);
    await loadDevices();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    savingEdit.value = false;
  }
}

// Implements [DEV-18]：查看设备影子，GET /api/v1/devices/{deviceId}/shadow
async function loadShadow() {
  if (!detailId.value) return;
  shadowLoading.value = true;
  try {
    shadow.value = await getDeviceShadow(detailId.value);
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    shadowLoading.value = false;
  }
}

// Implements [DEV-19]：设置设备影子期望态，POST /api/v1/devices/{deviceId}/shadow/desired
async function submitDesired() {
  if (!detailId.value) return;
  const raw = desiredJson.value.trim();
  if (!raw) {
    setMessage('desired 不能为空', 'error');
    return;
  }
  let parsed: Record<string, unknown>;
  try {
    parsed = JSON.parse(raw);
  } catch {
    setMessage('desired 必须是合法 JSON 对象', 'error');
    return;
  }
  if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) {
    setMessage('desired 必须是 JSON 对象', 'error');
    return;
  }
  savingDesired.value = true;
  try {
    await updateDesiredShadow(detailId.value, parsed);
    setMessage('期望态设置成功', 'success');
    desiredJson.value = '';
    await loadShadow();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    savingDesired.value = false;
  }
}

// Implements [DEV-20]：回写设备影子上报态 POST /api/v1/devices/{deviceId}/shadow/reported
async function submitReported() {
  if (!detailId.value) return;
  const raw = reportedJson.value.trim();
  if (!raw) {
    setMessage('reported 不能为空', 'error');
    return;
  }
  let parsed: Record<string, unknown>;
  try {
    parsed = JSON.parse(raw);
  } catch {
    setMessage('reported 必须是合法 JSON 对象', 'error');
    return;
  }
  if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) {
    setMessage('reported 必须是 JSON 对象', 'error');
    return;
  }
  savingReported.value = true;
  try {
    await updateReportedShadow(detailId.value, parsed);
    setMessage('上报态回写成功', 'success');
    reportedJson.value = '';
    await loadShadow();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    savingReported.value = false;
  }
}

// Implements [DEV-12]：查看全量设备列表 GET /api/v1/devices?homeId=
async function loadRestList() {
  if (!restHomeId.value.trim()) {
    setMessage('homeId 不能为空', 'error');
    return;
  }
  restListLoading.value = true;
  try {
    restList.value = await listDevicesByHomeId(restHomeId.value.trim());
  } catch (error) {
    restList.value = [];
    setMessage(getErrorMessage(error), 'error');
  } finally {
    restListLoading.value = false;
  }
}

// Implements [DEV-14]：分页查询设备 GET /api/v1/devices/page
async function loadRestPage() {
  restPageLoading.value = true;
  try {
    restPage.value = await getDeviceRESTPage({
      homeId: restHomeId.value.trim() || undefined,
      productKey: restQuery.productKey || undefined,
      status: restQuery.status || undefined,
      pageNo: restQuery.pageNo,
      pageSize: restQuery.pageSize
    });
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    restPageLoading.value = false;
  }
}

function formatJson(value?: Record<string, unknown> | null) {
  if (value == null) return '';
  try {
    return JSON.stringify(value, null, 2);
  } catch {
    return String(value);
  }
}

watch(() => authStore.selectedHomeId, (value) => {
  createForm.homeId = value;
  void loadDevices();
});

onMounted(() => {
  createForm.homeId = authStore.selectedHomeId;
  void loadDevices();
});
</script>

<template>
  <section class="page-section">
    <div class="page-header">
      <div>
        <h3>设备台账</h3>
        <p>纳管设备并维护台账，支持删除回收。</p>
      </div>
      <button class="admin-button" :disabled="loading" @click="loadDevices">
        {{ loading ? '加载中...' : '刷新设备' }}
      </button>
    </div>

    <p v-if="message" class="flash" :class="messageType === 'success' ? 'flash-success' : 'flash-error'">
      {{ message }}
    </p>

    <article class="panel">
      <h4>纳管设备</h4>
      <div class="form-grid">
        <input v-model="createForm.deviceName" class="admin-input" placeholder="设备名称（必填）" />
        <input v-model="createForm.productKey" class="admin-input" placeholder="productKey（必填）" />
        <input v-model="createForm.homeId" class="admin-input" placeholder="homeId（必填）" />
        <input v-model="createForm.deviceSn" class="admin-input" placeholder="deviceSn（可选）" />
        <input v-model="createForm.authIdentity" class="admin-input" placeholder="authIdentity（可选）" />
        <input v-model="createForm.globalDeviceId" class="admin-input" placeholder="globalDeviceId（可选）" />
        <input v-model="createForm.roomId" class="admin-input" placeholder="roomId（可选）" />
        <input v-model="createForm.gatewayId" class="admin-input" placeholder="gatewayId（子设备必填）" />
        <input v-model="createForm.firmwareVersion" class="admin-input" placeholder="firmwareVersion（可选）" />
      </div>
      <div class="form-actions">
        <button class="admin-button" :disabled="submitting" @click="submitDevice">
          {{ submitting ? '纳管中...' : '纳管设备' }}
        </button>
      </div>
    </article>

    <article class="panel">
      <div class="filter-row">
        <input v-model="query.productKey" class="admin-input" placeholder="productKey" />
        <select v-model="query.status" class="admin-input">
          <option value="">全部状态</option>
          <option value="0">未激活</option>
          <option value="1">在线</option>
          <option value="2">离线</option>
        </select>
        <button class="admin-button" @click="loadDevices">查询</button>
      </div>
      <table class="admin-table">
        <thead>
          <tr>
            <th>设备ID</th>
            <th>名称</th>
            <th>homeId</th>
            <th>productKey</th>
            <th>状态</th>
            <th>固件版本</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in page.records" :key="item.id">
            <td>{{ item.id }}</td>
            <td>{{ item.deviceName || '-' }}</td>
            <td>{{ item.homeId || '-' }}</td>
            <td>{{ item.productKey || '-' }}</td>
            <td>{{ item.status ?? '-' }}</td>
            <td>{{ item.firmwareVersion || '-' }}</td>
            <td class="action-cell">
              <button
                class="admin-button admin-button-secondary"
                :disabled="detailLoading && detailId === item.id"
                @click="openDetail(item.id)"
              >
                {{ detailLoading && detailId === item.id ? '加载中...' : '详情' }}
              </button>
              <button
                class="admin-button admin-button-secondary"
                :disabled="deletingId === item.id"
                @click="removeDevice(item.id)"
              >
                {{ deletingId === item.id ? '删除中...' : '删除' }}
              </button>
            </td>
          </tr>
        </tbody>
      </table>
      <p class="table-footer">total={{ page.total }} pageNo={{ page.pageNo }} pageSize={{ page.pageSize }}</p>
    </article>

    <!-- DEV-15/16/18/19：设备详情 · 属性编辑 · 影子查看/设置面板 -->
    <article v-if="detailId" class="panel">
      <div class="panel-row">
        <h4>设备详情 · {{ detail?.deviceName || detailId }}</h4>
        <div class="action-cell">
          <button class="admin-button admin-button-secondary" :disabled="detailLoading" @click="openDetail(detailId)">
            {{ detailLoading ? '加载中...' : '刷新详情' }}
          </button>
          <button class="admin-button admin-button-secondary" @click="closeDetail">关闭</button>
        </div>
      </div>

      <div class="form-grid">
        <input class="admin-input" :value="detail?.id || detailId" readonly placeholder="设备ID" />
        <input class="admin-input" :value="detail?.productKey || '-'" readonly placeholder="productKey" />
        <input class="admin-input" :value="detail?.globalDeviceId || '-'" readonly placeholder="globalDeviceId" />
        <input class="admin-input" :value="detail?.deviceSn || '-'" readonly placeholder="deviceSn" />
        <input class="admin-input" :value="detail?.authIdentity || '-'" readonly placeholder="authIdentity" />
        <input class="admin-input" :value="detail?.homeId || '-'" readonly placeholder="homeId" />
        <input class="admin-input" :value="detail?.roomId || '-'" readonly placeholder="roomId" />
        <input class="admin-input" :value="detail?.gatewayId || '-'" readonly placeholder="gatewayId" />
        <input class="admin-input" :value="detail?.firmwareVersion || '-'" readonly placeholder="firmwareVersion" />
        <input class="admin-input" :value="detail?.lastHeartbeatTime || '-'" readonly placeholder="lastHeartbeatTime" />
      </div>

      <h4 class="form-row">编辑设备属性</h4>
      <div class="form-grid">
        <input v-model="editForm.deviceName" class="admin-input" placeholder="deviceName" />
        <input v-model="editForm.globalDeviceId" class="admin-input" placeholder="globalDeviceId" />
        <input v-model="editForm.deviceSn" class="admin-input" placeholder="deviceSn" />
        <input v-model="editForm.authIdentity" class="admin-input" placeholder="authIdentity" />
        <input v-model="editForm.roomId" class="admin-input" placeholder="roomId" />
        <input v-model="editForm.gatewayId" class="admin-input" placeholder="gatewayId" />
        <input v-model="editForm.firmwareVersion" class="admin-input" placeholder="firmwareVersion" />
      </div>
      <div class="form-actions">
        <button class="admin-button" :disabled="savingEdit" @click="submitEdit">
          {{ savingEdit ? '保存中...' : '保存设备属性' }}
        </button>
      </div>

      <h4 class="form-row">设备影子（desired / reported / delta / meta）</h4>
      <div class="form-actions">
        <button class="admin-button admin-button-secondary" :disabled="shadowLoading" @click="loadShadow">
          {{ shadowLoading ? '加载中...' : '刷新影子' }}
        </button>
      </div>
      <div class="form-grid">
        <textarea class="admin-input admin-textarea" :value="formatJson(shadow?.desired)" readonly placeholder="desired（期望态）"></textarea>
        <textarea class="admin-input admin-textarea" :value="formatJson(shadow?.reported)" readonly placeholder="reported（上报态）"></textarea>
        <textarea class="admin-input admin-textarea" :value="formatJson(shadow?.delta)" readonly placeholder="delta（差异）"></textarea>
        <textarea class="admin-input admin-textarea" :value="formatJson(shadow?.meta)" readonly placeholder="meta（元数据）"></textarea>
      </div>

      <h4 class="form-row">设置期望态（desired）</h4>
      <textarea
        v-model="desiredJson"
        class="admin-input admin-textarea"
        placeholder='期望态 JSON 对象，例如 {"power":1}'
      ></textarea>
      <div class="form-actions">
        <button class="admin-button" :disabled="savingDesired" @click="submitDesired">
          {{ savingDesired ? '提交中...' : '设置期望态' }}
        </button>
        <small class="table-footer">提交后自动刷新影子</small>
      </div>

      <!-- DEV-20：回写设备影子上报态 -->
      <h4 class="form-row">回写上报态（reported）</h4>
      <textarea
        v-model="reportedJson"
        class="admin-input admin-textarea"
        placeholder='上报态 JSON 对象，例如 {"power":1,"brightness":80}'
      ></textarea>
      <div class="form-actions">
        <button class="admin-button" :disabled="savingReported" @click="submitReported">
          {{ savingReported ? '提交中...' : '回写上报态' }}
        </button>
        <small class="table-footer">提交后自动刷新影子</small>
      </div>
    </article>

    <!-- DEV-12 / DEV-14：REST 直连设备列表（/api/v1/devices 与 /api/v1/devices/page） -->
    <article class="panel">
      <div class="panel-row">
        <h4>REST 直连设备列表</h4>
        <div class="filter-row">
          <input v-model="restHomeId" class="admin-input" placeholder="homeId（全量列表必填）" />
          <button class="admin-button" :disabled="restListLoading" @click="loadRestList">
            {{ restListLoading ? '加载中...' : '全量列表（DEV-12）' }}
          </button>
        </div>
      </div>
      <table class="admin-table">
        <thead>
          <tr>
            <th>设备ID</th>
            <th>名称</th>
            <th>homeId</th>
            <th>productKey</th>
            <th>状态</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in restList" :key="item.id">
            <td>{{ item.id }}</td>
            <td>{{ item.deviceName || '-' }}</td>
            <td>{{ item.homeId || '-' }}</td>
            <td>{{ item.productKey || '-' }}</td>
            <td>{{ item.status ?? '-' }}</td>
          </tr>
        </tbody>
      </table>
      <p class="table-footer">GET /api/v1/devices 共 {{ restList.length }} 条</p>

      <div class="filter-row">
        <input v-model="restQuery.productKey" class="admin-input" placeholder="productKey" />
        <select v-model="restQuery.status" class="admin-input">
          <option value="">全部状态</option>
          <option value="0">未激活</option>
          <option value="1">在线</option>
          <option value="2">离线</option>
        </select>
        <input v-model.number="restQuery.pageNo" class="admin-input" type="number" placeholder="pageNo" />
        <input v-model.number="restQuery.pageSize" class="admin-input" type="number" placeholder="pageSize" />
        <button class="admin-button" :disabled="restPageLoading" @click="loadRestPage">
          {{ restPageLoading ? '加载中...' : '分页查询（DEV-14）' }}
        </button>
      </div>
      <table class="admin-table">
        <thead>
          <tr>
            <th>设备ID</th>
            <th>名称</th>
            <th>homeId</th>
            <th>productKey</th>
            <th>状态</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in restPage.records" :key="item.id">
            <td>{{ item.id }}</td>
            <td>{{ item.deviceName || '-' }}</td>
            <td>{{ item.homeId || '-' }}</td>
            <td>{{ item.productKey || '-' }}</td>
            <td>{{ item.status ?? '-' }}</td>
          </tr>
        </tbody>
      </table>
      <p class="table-footer">
        GET /api/v1/devices/page total={{ restPage.total }} pageNo={{ restPage.pageNo }} pageSize={{ restPage.pageSize }}
      </p>
    </article>
  </section>
</template>

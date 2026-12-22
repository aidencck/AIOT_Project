<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { getDevicePage } from '@/api/admin';
import { getCommand, submitCommand } from '@/api/commands';
import { getErrorMessage } from '@/utils/error';
import type { AdminDeviceRecord } from '@/types/admin';
import type { CommandResp, DeviceCommandResp } from '@/types/commands';

const devices = ref<AdminDeviceRecord[]>([]);
const deviceLoading = ref(false);
const deviceId = ref('');
const commandName = ref('');
const paramsText = ref('');
const traceId = ref('');
const submitting = ref(false);
const submitted = ref<CommandResp | null>(null);
const queryCommandId = ref('');
const refreshing = ref(false);
const record = ref<DeviceCommandResp | null>(null);
const message = ref('');
const messageType = ref<'success' | 'error'>('success');

function setMessage(text: string, type: 'success' | 'error' = 'success') {
  message.value = text;
  messageType.value = type;
}

function formatJson(value?: Record<string, unknown> | null) {
  if (value == null) return '';
  try {
    return JSON.stringify(value, null, 2);
  } catch {
    return String(value);
  }
}

// PENDING / SENT 中性，ACKED 成功，FAILED / TIMEOUT 失败
function statusBadgeClass(status?: string) {
  switch (status) {
    case 'ACKED':
      return 'flash-success';
    case 'FAILED':
    case 'TIMEOUT':
      return 'flash-error';
    default:
      return '';
  }
}

async function loadDevices() {
  deviceLoading.value = true;
  try {
    const page = await getDevicePage({ pageNo: 1, pageSize: 50 });
    devices.value = page.records;
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    deviceLoading.value = false;
  }
}

// 解析 params 文本域：空 → undefined；非法/非对象 → null（表示错误）
function parseParams(): Record<string, unknown> | undefined | null {
  const raw = paramsText.value.trim();
  if (!raw) return undefined;
  let parsed: unknown;
  try {
    parsed = JSON.parse(raw);
  } catch {
    setMessage('params 必须是合法 JSON', 'error');
    return null;
  }
  if (typeof parsed !== 'object' || parsed === null || Array.isArray(parsed)) {
    setMessage('params 必须是 JSON 对象', 'error');
    return null;
  }
  return parsed as Record<string, unknown>;
}

// Implements [CMD-01]：下发设备指令，POST /api/v1/devices/{deviceId}/commands
async function submit() {
  if (!deviceId.value.trim()) {
    setMessage('设备ID不能为空', 'error');
    return;
  }
  if (!commandName.value.trim()) {
    setMessage('指令名称不能为空', 'error');
    return;
  }
  const params = parseParams();
  if (params === null) return;

  submitting.value = true;
  try {
    const resp = await submitCommand(deviceId.value.trim(), {
      commandName: commandName.value.trim(),
      params,
      traceId: traceId.value.trim() || undefined
    });
    submitted.value = resp;
    record.value = null;
    queryCommandId.value = resp.commandId;
    setMessage(`指令下发成功：commandId=${resp.commandId} status=${resp.status}`, 'success');
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    submitting.value = false;
  }
}

// Implements [CMD-02]：查询设备指令回执，GET /api/v1/devices/{deviceId}/commands/{commandId}
async function refreshStatus() {
  if (!deviceId.value.trim()) {
    setMessage('设备ID不能为空', 'error');
    return;
  }
  const commandId = (queryCommandId.value || submitted.value?.commandId || '').trim();
  if (!commandId) {
    setMessage('请填写指令ID', 'error');
    return;
  }
  refreshing.value = true;
  try {
    record.value = await getCommand(deviceId.value.trim(), commandId);
    setMessage('指令状态已刷新', 'success');
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    refreshing.value = false;
  }
}

onMounted(() => {
  void loadDevices();
});
</script>

<template>
  <section class="page-section">
    <div class="page-header">
      <div>
        <h3>设备指令</h3>
        <p>下发设备指令并查询回执，闭环指令生命周期。</p>
      </div>
      <button class="admin-button admin-button-secondary" :disabled="deviceLoading" @click="loadDevices">
        {{ deviceLoading ? '加载中...' : '刷新设备' }}
      </button>
    </div>

    <p v-if="message" class="flash" :class="messageType === 'success' ? 'flash-success' : 'flash-error'">
      {{ message }}
    </p>

    <article class="panel">
      <h4>下发指令</h4>
      <div class="filter-row">
        <input v-model="deviceId" class="admin-input" placeholder="设备ID（可手填）" />
        <select v-model="deviceId" class="admin-input">
          <option value="">从设备列表选择</option>
          <option v-for="item in devices" :key="item.id" :value="item.id">
            {{ item.deviceName || item.id }}
          </option>
        </select>
      </div>

      <div class="form-grid">
        <input v-model="commandName" class="admin-input" placeholder="commandName（必填）" />
        <input v-model="traceId" class="admin-input" placeholder="traceId（可选）" />
      </div>

      <textarea
        v-model="paramsText"
        class="admin-input admin-textarea form-row"
        placeholder='params（可选，JSON 对象），例如 {"power":1}'
      ></textarea>

      <div class="form-actions">
        <button class="admin-button" :disabled="submitting" @click="submit">
          {{ submitting ? '下发中...' : '下发指令' }}
        </button>
        <small class="table-footer">下发后自动带入 commandId 供回执查询</small>
      </div>

      <div v-if="submitted" class="form-grid">
        <input class="admin-input" :value="submitted.commandId" readonly placeholder="commandId" />
        <input class="admin-input" :value="submitted.messageId" readonly placeholder="messageId" />
        <input class="admin-input" :value="submitted.status" readonly placeholder="status" />
      </div>
    </article>

    <article class="panel">
      <div class="panel-row">
        <h4>查询回执</h4>
        <div class="filter-row">
          <input v-model="queryCommandId" class="admin-input" placeholder="指令ID（commandId）" />
          <button class="admin-button" :disabled="refreshing" @click="refreshStatus">
            {{ refreshing ? '刷新中...' : '刷新状态' }}
          </button>
        </div>
      </div>

      <template v-if="record">
        <div class="form-grid">
          <input class="admin-input" :value="record.commandId || '-'" readonly placeholder="commandId" />
          <input class="admin-input" :value="record.messageId || '-'" readonly placeholder="messageId" />
          <input class="admin-input" :value="record.source || '-'" readonly placeholder="source" />
          <input class="admin-input" :value="record.traceId || '-'" readonly placeholder="traceId" />
          <input class="admin-input" :value="record.createdAt || '-'" readonly placeholder="createdAt" />
          <input class="admin-input" :value="record.updatedAt || '-'" readonly placeholder="updatedAt" />
          <input class="admin-input" :value="record.ackedAt || '-'" readonly placeholder="ackedAt" />
          <input class="admin-input" :value="record.deviceId || deviceId || '-'" readonly placeholder="deviceId" />
        </div>

        <div class="form-row">
          <span>status：</span>
          <span class="flash" :class="statusBadgeClass(record.status)">{{ record.status || '-' }}</span>
        </div>

        <p v-if="record.errorMessage" class="flash flash-error form-row">{{ record.errorMessage }}</p>

        <textarea
          class="admin-input admin-textarea form-row"
          :value="formatJson(record.params)"
          readonly
          placeholder="params"
        ></textarea>
      </template>
      <p v-else class="table-footer">尚未查询到回执，填写 commandId 后点击「刷新状态」。</p>
    </article>
  </section>
</template>

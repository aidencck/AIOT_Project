<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue';
import { getOtaPage } from '@/api/admin';
import {
  cancelOtaTask,
  createFirmwarePackage,
  createOtaTask,
  deleteFirmwarePackage,
  getOtaTask,
  listFirmwarePackages,
  listOtaTasks
} from '@/api/ota';
import { useAuthStore } from '@/stores/auth';
import { getErrorMessage } from '@/utils/error';
import type { AdminOtaTaskRecord, PageResponse } from '@/types/admin';
import type { FirmwarePackageResp, OtaUpgradeTaskResp } from '@/types/ota';

const authStore = useAuthStore();
const loading = ref(false);
const packagesLoading = ref(false);
const deletingPackageId = ref('');
const cancellingTaskId = ref('');
const packages = ref<FirmwarePackageResp[]>([]);
const packageFilter = ref('');
const message = ref('');
const messageType = ref<'success' | 'error'>('success');
const page = ref<PageResponse<AdminOtaTaskRecord>>({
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

// DEV-22：创建固件包表单
const pkgForm = reactive({
  productKey: '',
  version: '',
  downloadUrl: '',
  checksum: '',
  releaseNotes: ''
});
const creatingPkg = ref(false);

// DEV-24：REST 直连 OTA 升级任务列表
const restTasksHomeId = ref(authStore.selectedHomeId);
const restTasks = ref<OtaUpgradeTaskResp[]>([]);
const restTasksLoading = ref(false);

// DEV-25：创建 OTA 升级任务表单
const taskForm = reactive({
  homeId: authStore.selectedHomeId,
  productKey: '',
  packageId: '',
  deviceIds: ''
});
const creatingTask = ref(false);

// DEV-26：OTA 任务详情
const taskDetailId = ref('');
const taskDetailLoading = ref(false);
const taskDetail = ref<OtaUpgradeTaskResp | null>(null);

function setMessage(text: string, type: 'success' | 'error' = 'success') {
  message.value = text;
  messageType.value = type;
}

async function loadOtaTasks() {
  loading.value = true;
  try {
    page.value = await getOtaPage({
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

async function loadPackages() {
  packagesLoading.value = true;
  try {
    packages.value = await listFirmwarePackages(packageFilter.value.trim() || undefined);
  } catch (error) {
    packages.value = [];
    setMessage(getErrorMessage(error), 'error');
  } finally {
    packagesLoading.value = false;
  }
}

async function removePackage(item: FirmwarePackageResp) {
  if (!window.confirm(`确定删除固件包「${item.version || item.packageId}」吗？`)) return;
  deletingPackageId.value = item.packageId;
  try {
    await deleteFirmwarePackage(item.packageId);
    setMessage('固件包删除成功', 'success');
    await loadPackages();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    deletingPackageId.value = '';
  }
}

async function cancelTask(item: AdminOtaTaskRecord) {
  if (!window.confirm(`确定取消任务「${item.taskId}」吗？`)) return;
  cancellingTaskId.value = item.taskId;
  try {
    await cancelOtaTask(item.taskId);
    setMessage(`任务 ${item.taskId} 已取消`, 'success');
    await loadOtaTasks();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    cancellingTaskId.value = '';
  }
}

// Implements [DEV-22]：创建固件包 POST /api/v1/ota/firmware-packages
async function submitPackage() {
  if (!pkgForm.productKey.trim() || !pkgForm.version.trim() || !pkgForm.downloadUrl.trim()) {
    setMessage('productKey、version、downloadUrl 不能为空', 'error');
    return;
  }
  creatingPkg.value = true;
  try {
    const packageId = await createFirmwarePackage({
      productKey: pkgForm.productKey.trim(),
      version: pkgForm.version.trim(),
      downloadUrl: pkgForm.downloadUrl.trim(),
      checksum: pkgForm.checksum.trim() || undefined,
      releaseNotes: pkgForm.releaseNotes.trim() || undefined
    });
    setMessage(`固件包创建成功：${packageId}`, 'success');
    pkgForm.productKey = '';
    pkgForm.version = '';
    pkgForm.downloadUrl = '';
    pkgForm.checksum = '';
    pkgForm.releaseNotes = '';
    await loadPackages();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    creatingPkg.value = false;
  }
}

// Implements [DEV-24]：查看 OTA 升级任务列表 GET /api/v1/ota/tasks?homeId=
async function loadRestTasks() {
  restTasksLoading.value = true;
  try {
    restTasks.value = await listOtaTasks(restTasksHomeId.value.trim() || undefined);
  } catch (error) {
    restTasks.value = [];
    setMessage(getErrorMessage(error), 'error');
  } finally {
    restTasksLoading.value = false;
  }
}

// Implements [DEV-25]：创建 OTA 升级任务 POST /api/v1/ota/tasks
async function submitTask() {
  if (!taskForm.homeId.trim() || !taskForm.productKey.trim() || !taskForm.packageId.trim()) {
    setMessage('homeId、productKey、packageId 不能为空', 'error');
    return;
  }
  const deviceIds = taskForm.deviceIds
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean);
  if (!deviceIds.length) {
    setMessage('deviceIds 至少填写一个（逗号分隔）', 'error');
    return;
  }
  creatingTask.value = true;
  try {
    const taskId = await createOtaTask({
      homeId: taskForm.homeId.trim(),
      productKey: taskForm.productKey.trim(),
      packageId: taskForm.packageId.trim(),
      deviceIds
    });
    setMessage(`OTA 任务创建成功：${taskId}`, 'success');
    taskForm.productKey = '';
    taskForm.packageId = '';
    taskForm.deviceIds = '';
    await loadRestTasks();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    creatingTask.value = false;
  }
}

// Implements [DEV-26]：查看 OTA 任务详情 GET /api/v1/ota/tasks/{taskId}
async function openTaskDetail(taskId: string) {
  taskDetailId.value = taskId;
  taskDetailLoading.value = true;
  try {
    taskDetail.value = await getOtaTask(taskId);
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    taskDetailLoading.value = false;
  }
}

function closeTaskDetail() {
  taskDetailId.value = '';
  taskDetail.value = null;
}

watch(() => authStore.selectedHomeId, (value) => {
  taskForm.homeId = value;
  restTasksHomeId.value = value;
  void loadOtaTasks();
});

onMounted(() => {
  void loadOtaTasks();
  void loadPackages();
});
</script>

<template>
  <section class="page-section">
    <div class="page-header">
      <div>
        <h3>OTA 治理</h3>
        <p>聚焦版本任务治理，不把升级控制逻辑下沉到前端页面。</p>
      </div>
      <button class="admin-button" :disabled="loading" @click="loadOtaTasks">
        {{ loading ? '加载中...' : '刷新 OTA' }}
      </button>
    </div>

    <p v-if="message" class="flash" :class="messageType === 'success' ? 'flash-success' : 'flash-error'">
      {{ message }}
    </p>

    <article class="panel">
      <div class="panel-row">
        <h4>固件包</h4>
        <div class="filter-row">
          <input v-model="packageFilter" class="admin-input" placeholder="productKey（可选过滤）" />
          <button class="admin-button" :disabled="packagesLoading" @click="loadPackages">
            {{ packagesLoading ? '加载中...' : '查询' }}
          </button>
        </div>
      </div>

      <!-- DEV-22：创建固件包 -->
      <h4 class="form-row">创建固件包</h4>
      <div class="form-grid">
        <input v-model="pkgForm.productKey" class="admin-input" placeholder="productKey（必填）" />
        <input v-model="pkgForm.version" class="admin-input" placeholder="version（必填）" />
        <input v-model="pkgForm.downloadUrl" class="admin-input" placeholder="downloadUrl（必填）" />
        <input v-model="pkgForm.checksum" class="admin-input" placeholder="checksum（可选）" />
        <input v-model="pkgForm.releaseNotes" class="admin-input" placeholder="releaseNotes（可选）" />
      </div>
      <div class="form-actions">
        <button class="admin-button" :disabled="creatingPkg" @click="submitPackage">
          {{ creatingPkg ? '创建中...' : '创建固件包' }}
        </button>
      </div>

      <table class="admin-table">
        <thead>
          <tr>
            <th>packageId</th>
            <th>productKey</th>
            <th>版本</th>
            <th>下载地址</th>
            <th>校验和</th>
            <th>发布说明</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in packages" :key="item.packageId">
            <td>{{ item.packageId }}</td>
            <td>{{ item.productKey || '-' }}</td>
            <td>{{ item.version || '-' }}</td>
            <td>{{ item.downloadUrl || '-' }}</td>
            <td>{{ item.checksum || '-' }}</td>
            <td>{{ item.releaseNotes || '-' }}</td>
            <td>{{ item.status ?? '-' }}</td>
            <td class="action-cell">
              <button
                class="admin-button admin-button-secondary"
                :disabled="deletingPackageId === item.packageId"
                @click="removePackage(item)"
              >
                {{ deletingPackageId === item.packageId ? '删除中...' : '删除' }}
              </button>
            </td>
          </tr>
        </tbody>
      </table>
      <p class="table-footer">共 {{ packages.length }} 个固件包</p>
    </article>

    <article class="panel">
      <div class="filter-row">
        <input v-model="query.productKey" class="admin-input" placeholder="productKey" />
        <select v-model="query.status" class="admin-input">
          <option value="">全部状态</option>
          <option value="1">进行中</option>
          <option value="2">已完成</option>
        </select>
        <button class="admin-button" @click="loadOtaTasks">查询</button>
      </div>
      <table class="admin-table">
        <thead>
          <tr>
            <th>任务ID</th>
            <th>homeId</th>
            <th>productKey</th>
            <th>目标版本</th>
            <th>状态</th>
            <th>成功/失败/总数</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in page.records" :key="item.taskId">
            <td>{{ item.taskId }}</td>
            <td>{{ item.homeId || '-' }}</td>
            <td>{{ item.productKey || '-' }}</td>
            <td>{{ item.targetVersion || '-' }}</td>
            <td>{{ item.status ?? '-' }}</td>
            <td>{{ item.successCount || 0 }}/{{ item.failedCount || 0 }}/{{ item.totalCount || 0 }}</td>
            <td class="action-cell">
              <button
                class="admin-button admin-button-secondary"
                :disabled="cancellingTaskId === item.taskId || item.status !== 1"
                @click="cancelTask(item)"
              >
                {{ cancellingTaskId === item.taskId ? '取消中...' : '取消' }}
              </button>
            </td>
          </tr>
        </tbody>
      </table>
      <p class="table-footer">total={{ page.total }} pageNo={{ page.pageNo }} pageSize={{ page.pageSize }}</p>
    </article>

    <!-- DEV-24 / DEV-25 / DEV-26：REST 直连 OTA 升级任务（列表 / 创建 / 详情） -->
    <article class="panel">
      <div class="panel-row">
        <h4>REST 直连 OTA 升级任务</h4>
        <div class="filter-row">
          <input v-model="restTasksHomeId" class="admin-input" placeholder="homeId（可选过滤）" />
          <button class="admin-button" :disabled="restTasksLoading" @click="loadRestTasks">
            {{ restTasksLoading ? '加载中...' : '任务列表（DEV-24）' }}
          </button>
        </div>
      </div>

      <h4 class="form-row">创建 OTA 升级任务（DEV-25）</h4>
      <div class="form-grid">
        <input v-model="taskForm.homeId" class="admin-input" placeholder="homeId（必填）" />
        <input v-model="taskForm.productKey" class="admin-input" placeholder="productKey（必填）" />
        <input v-model="taskForm.packageId" class="admin-input" placeholder="packageId（必填）" />
        <input v-model="taskForm.deviceIds" class="admin-input" placeholder="deviceIds（逗号分隔，至少一个）" />
      </div>
      <div class="form-actions">
        <button class="admin-button" :disabled="creatingTask" @click="submitTask">
          {{ creatingTask ? '创建中...' : '创建 OTA 任务' }}
        </button>
      </div>

      <table class="admin-table">
        <thead>
          <tr>
            <th>任务ID</th>
            <th>homeId</th>
            <th>productKey</th>
            <th>packageId</th>
            <th>目标版本</th>
            <th>状态</th>
            <th>成功/失败/总数</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in restTasks" :key="item.taskId">
            <td>{{ item.taskId }}</td>
            <td>{{ item.homeId || '-' }}</td>
            <td>{{ item.productKey || '-' }}</td>
            <td>{{ item.packageId || '-' }}</td>
            <td>{{ item.targetVersion || '-' }}</td>
            <td>{{ item.status ?? '-' }}</td>
            <td>{{ item.successCount || 0 }}/{{ item.failedCount || 0 }}/{{ item.totalCount || 0 }}</td>
            <td class="action-cell">
              <button
                class="admin-button admin-button-secondary"
                :disabled="taskDetailLoading && taskDetailId === item.taskId"
                @click="openTaskDetail(item.taskId)"
              >
                {{ taskDetailLoading && taskDetailId === item.taskId ? '加载中...' : '详情' }}
              </button>
            </td>
          </tr>
        </tbody>
      </table>
      <p class="table-footer">GET /api/v1/ota/tasks 共 {{ restTasks.length }} 条</p>

      <div v-if="taskDetailId" class="panel">
        <div class="panel-row">
          <h4>任务详情 · {{ taskDetail?.taskId || taskDetailId }}</h4>
          <div class="action-cell">
            <button
              class="admin-button admin-button-secondary"
              :disabled="taskDetailLoading"
              @click="openTaskDetail(taskDetailId)"
            >
              {{ taskDetailLoading ? '加载中...' : '刷新详情' }}
            </button>
            <button class="admin-button admin-button-secondary" @click="closeTaskDetail">关闭</button>
          </div>
        </div>
        <ul class="snapshot-list">
          <li>任务ID: {{ taskDetail?.taskId || '-' }}</li>
          <li>homeId: {{ taskDetail?.homeId || '-' }}</li>
          <li>productKey: {{ taskDetail?.productKey || '-' }}</li>
          <li>packageId: {{ taskDetail?.packageId || '-' }}</li>
          <li>目标版本: {{ taskDetail?.targetVersion || '-' }}</li>
          <li>状态: {{ taskDetail?.status ?? '-' }}</li>
          <li>
            成功/失败/总数:
            {{ taskDetail?.successCount || 0 }}/{{ taskDetail?.failedCount || 0 }}/{{ taskDetail?.totalCount || 0 }}
          </li>
        </ul>
      </div>
    </article>
  </section>
</template>

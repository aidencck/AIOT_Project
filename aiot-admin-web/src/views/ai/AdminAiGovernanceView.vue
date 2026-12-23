<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import {
  getAiBusinessLiveFlow,
  getAiEvalReportByScene,
  getAiEvalReports,
  getAiPersistenceHistoryDetail,
  getAiPersistenceQuery,
  getAiPersistenceStatus,
  getRuleEngineBusinessLiveFlow,
  getRuleEnginePersistenceHistoryDetail,
  getRuleEnginePersistenceQuery
} from '@/api/admin';
import { drainAiControlPlane } from '@/api/ops';
import { useAuthStore } from '@/stores/auth';
import { getErrorMessage } from '@/utils/error';
import type {
  AdminAiEvalReport,
  AdminBusinessLiveFlow,
  AdminHistoryItem,
  AdminPersistenceQueryResponse,
  AiBusinessLiveFlowStatus,
  AiEvalReport,
  AiPersistenceHistoryDetail,
  AiPersistenceStatusResp
} from '@/types/admin';
import type { ControlPlaneDrainResp } from '@/types/ops';

const authStore = useAuthStore();
const loading = ref(false);
const draining = ref(false);
const reports = ref<AdminAiEvalReport[]>([]);
const businessLiveFlow = ref<AdminBusinessLiveFlow | null>(null);
const history = ref<AdminHistoryItem[]>([]);
const message = ref('');
const messageType = ref<'success' | 'error'>('success');
const drainResult = ref<ControlPlaneDrainResp | null>(null);

const drainForm = reactive({
  dryRun: true,
  batchSize: undefined as number | undefined,
  stores: ''
});

// OPS-19：指定场景 AI 评测回归门结果
const sceneType = ref('');
const sceneEvalLoading = ref(false);
const sceneEval = ref<AiEvalReport | null>(null);

// OPS-20：AI 持久化状态
const persistenceStatus = ref<AiPersistenceStatusResp | null>(null);
const persistenceStatusLoading = ref(false);

// OPS-21：查询 AI 持久化数据（rule-engine）
const persistenceQuery = ref<AdminPersistenceQueryResponse | null>(null);
const persistenceQueryLoading = ref(false);

// OPS-22：AI 业务实时流（rule-engine）
const liveFlowStatus = ref<AiBusinessLiveFlowStatus | null>(null);
const liveFlowLoading = ref(false);

// OPS-08 / OPS-23：AI 持久化历史明细
const historyForm = reactive({
  reportType: '',
  occurredAt: undefined as number | undefined
});
const historyLoading = ref(false);
const historyDetail = ref<AiPersistenceHistoryDetail | null>(null);
const historyDetailSource = ref<'admin-console' | 'rule-engine' | ''>('');

function setMessage(text: string, type: 'success' | 'error' = 'success') {
  message.value = text;
  messageType.value = type;
}

async function loadAiData() {
  loading.value = true;
  try {
    const [reportData, liveFlowData, queryData] = await Promise.all([
      getAiEvalReports(),
      getAiBusinessLiveFlow(),
      getAiPersistenceQuery()
    ]);
    reports.value = reportData;
    businessLiveFlow.value = liveFlowData;
    history.value = [
      ...((queryData.businessLiveFlow?.recentHistory || []) as AdminHistoryItem[]),
      ...((queryData.controlPlaneDrain?.recentHistory || []) as AdminHistoryItem[])
    ].sort((left, right) => (right.occurredAt || 0) - (left.occurredAt || 0));
  } finally {
    loading.value = false;
  }
}

async function drain() {
  draining.value = true;
  try {
    drainResult.value = await drainAiControlPlane({
      operator: authStore.nickname,
      dryRun: drainForm.dryRun,
      batchSize: drainForm.batchSize || undefined,
      stores: drainForm.stores
        ? drainForm.stores.split(',').map((item) => item.trim()).filter(Boolean)
        : undefined
    });
    setMessage('控制面排空已提交', 'success');
    await loadAiData();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    draining.value = false;
  }
}

// Implements [OPS-19]：指定场景 AI 评测回归门结果 GET /api/v1/admin/ai/evals/{sceneType}/regression-gate
async function loadSceneEval() {
  if (!sceneType.value.trim()) {
    setMessage('sceneType 不能为空', 'error');
    return;
  }
  sceneEvalLoading.value = true;
  try {
    sceneEval.value = await getAiEvalReportByScene(sceneType.value.trim());
  } catch (error) {
    sceneEval.value = null;
    setMessage(getErrorMessage(error), 'error');
  } finally {
    sceneEvalLoading.value = false;
  }
}

// Implements [OPS-20]：查看 AI 持久化状态 GET /api/v1/admin/ai/persistence/status
async function loadPersistenceStatus() {
  persistenceStatusLoading.value = true;
  try {
    persistenceStatus.value = await getAiPersistenceStatus();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    persistenceStatusLoading.value = false;
  }
}

// Implements [OPS-21]：查询 AI 持久化数据 GET /api/v1/admin/ai/persistence/query
async function loadPersistenceQuery() {
  persistenceQueryLoading.value = true;
  try {
    persistenceQuery.value = await getRuleEnginePersistenceQuery();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    persistenceQueryLoading.value = false;
  }
}

// Implements [OPS-22]：查看 AI 业务实时流 GET /api/v1/admin/ai/persistence/business-live-flow
async function loadLiveFlowStatus() {
  liveFlowLoading.value = true;
  try {
    liveFlowStatus.value = await getRuleEngineBusinessLiveFlow();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    liveFlowLoading.value = false;
  }
}

// Implements [OPS-08] / [OPS-23]：查看 AI 持久化历史明细
// OPS-08 → admin-console 镜像；OPS-23 → rule-engine 原端点
async function loadHistoryDetail(source: 'admin-console' | 'rule-engine') {
  if (!historyForm.reportType.trim() || historyForm.occurredAt == null) {
    setMessage('reportType 与 occurredAt 不能为空', 'error');
    return;
  }
  historyLoading.value = true;
  historyDetailSource.value = source;
  try {
    const reportType = historyForm.reportType.trim();
    const occurredAt = historyForm.occurredAt;
    historyDetail.value =
      source === 'admin-console'
        ? await getAiPersistenceHistoryDetail(reportType, occurredAt)
        : await getRuleEnginePersistenceHistoryDetail(reportType, occurredAt);
  } catch (error) {
    historyDetail.value = null;
    setMessage(getErrorMessage(error), 'error');
  } finally {
    historyLoading.value = false;
  }
}

onMounted(() => {
  void loadAiData();
});
</script>

<template>
  <section class="page-section">
    <div class="page-header">
      <div>
        <h3>AI 治理</h3>
        <p>统一承接 AI 门禁、活体验证和持久化历史，不在前端拼接底层实现。</p>
      </div>
      <button class="admin-button" :disabled="loading" @click="loadAiData">
        {{ loading ? '加载中...' : '刷新 AI 治理' }}
      </button>
    </div>

    <p v-if="message" class="flash" :class="messageType === 'success' ? 'flash-success' : 'flash-error'">
      {{ message }}
    </p>

    <div class="two-column-grid">
      <article class="panel">
        <h4>AI 业务活体验证</h4>
        <ul class="snapshot-list">
          <li>报告存在: {{ businessLiveFlow?.reportExists ? '是' : '否' }}</li>
          <li>验证成功: {{ businessLiveFlow?.success ? '是' : '否' }}</li>
          <li>场景: {{ businessLiveFlow?.scene || '-' }}</li>
          <li>全局设备ID: {{ businessLiveFlow?.globalDeviceId || '-' }}</li>
          <li>认证标识: {{ businessLiveFlow?.authIdentity || '-' }}</li>
          <li>事件ID: {{ businessLiveFlow?.eventId || '-' }}</li>
        </ul>
      </article>

      <article class="panel">
        <h4>AI 门禁结果</h4>
        <table class="admin-table">
          <thead>
            <tr>
              <th>场景</th>
              <th>报告存在</th>
              <th>门禁结果</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in reports" :key="item.sceneType">
              <td>{{ item.sceneType }}</td>
              <td>{{ item.exists ? '是' : '否' }}</td>
              <td>{{ item.gatePassed ? '通过' : '未通过' }}</td>
            </tr>
          </tbody>
        </table>
      </article>
    </div>

    <article class="panel">
      <h4>控制面排空</h4>
      <div class="filter-row">
        <label class="admin-input">
          <input v-model="drainForm.dryRun" type="checkbox" />
          dryRun 演练
        </label>
        <input
          v-model.number="drainForm.batchSize"
          class="admin-input"
          type="number"
          placeholder="batchSize（可选）"
        />
        <input v-model="drainForm.stores" class="admin-input" placeholder="stores（逗号分隔，可选）" />
        <button class="admin-button" :disabled="draining" @click="drain">
          {{ draining ? '排空中...' : '执行排空' }}
        </button>
      </div>
      <ul v-if="drainResult" class="snapshot-list">
        <li>accepted: {{ drainResult.accepted == null ? '-' : (drainResult.accepted ? '是' : '否') }}</li>
        <li>dryRun: {{ drainResult.dryRun ? 'DRY_RUN' : 'APPLY' }}</li>
        <li>batchSize: {{ drainResult.batchSize ?? '-' }}</li>
        <li>message: {{ drainResult.message || '-' }}</li>
      </ul>
    </article>

    <article class="panel">
      <h4>AI 持久化历史</h4>
      <table class="admin-table">
        <thead>
          <tr>
            <th>类型</th>
            <th>时间</th>
            <th>执行人</th>
            <th>场景</th>
            <th>结果</th>
            <th>模式</th>
            <th>信息</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="item in history" :key="`${item.reportType}-${item.occurredAt}`">
            <td>{{ item.reportType }}</td>
            <td>{{ item.occurredAt }}</td>
            <td>{{ item.operator || '-' }}</td>
            <td>{{ item.scene || '-' }}</td>
            <td>{{ item.success === true || item.accepted === true ? '成功' : '待确认' }}</td>
            <td>{{ item.dryRun ? 'DRY_RUN' : 'APPLY' }}</td>
            <td>{{ item.message || '-' }}</td>
          </tr>
        </tbody>
      </table>
    </article>

    <!-- OPS-08 / OPS-23：AI 持久化历史明细（admin-console 镜像 / rule-engine 原端点） -->
    <article class="panel">
      <h4>AI 持久化历史明细（OPS-08 / OPS-23）</h4>
      <div class="filter-row">
        <input v-model="historyForm.reportType" class="admin-input" placeholder="reportType（必填）" />
        <input
          v-model.number="historyForm.occurredAt"
          class="admin-input"
          type="number"
          placeholder="occurredAt（毫秒时间戳，必填）"
        />
        <button
          class="admin-button"
          :disabled="historyLoading"
          @click="loadHistoryDetail('admin-console')"
        >
          {{ historyLoading && historyDetailSource === 'admin-console' ? '加载中...' : '查询明细（OPS-08）' }}
        </button>
        <button
          class="admin-button admin-button-secondary"
          :disabled="historyLoading"
          @click="loadHistoryDetail('rule-engine')"
        >
          {{ historyLoading && historyDetailSource === 'rule-engine' ? '加载中...' : '查询明细（OPS-23）' }}
        </button>
      </div>
      <ul v-if="historyDetail" class="snapshot-list">
        <li>reportType: {{ historyDetail.reportType || '-' }}</li>
        <li>occurredAt: {{ historyDetail.occurredAt ?? '-' }}</li>
        <li>reportPath: {{ historyDetail.reportPath || '-' }}</li>
        <li>exists: {{ historyDetail.exists == null ? '-' : historyDetail.exists ? '是' : '否' }}</li>
        <li>operator: {{ historyDetail.operator || '-' }}</li>
        <li>scene: {{ historyDetail.scene || '-' }}</li>
        <li>message: {{ historyDetail.message || '-' }}</li>
      </ul>
    </article>

    <!-- OPS-19：指定场景 AI 评测回归门结果 -->
    <article class="panel">
      <h4>指定场景回归门结果（OPS-19）</h4>
      <div class="filter-row">
        <input v-model="sceneType" class="admin-input" placeholder="sceneType（必填）" />
        <button class="admin-button" :disabled="sceneEvalLoading" @click="loadSceneEval">
          {{ sceneEvalLoading ? '查询中...' : '查询回归门' }}
        </button>
      </div>
      <ul v-if="sceneEval" class="snapshot-list">
        <li>sceneType: {{ sceneEval.sceneType || '-' }}</li>
        <li>reportPath: {{ sceneEval.reportPath || '-' }}</li>
        <li>exists: {{ sceneEval.exists == null ? '-' : sceneEval.exists ? '是' : '否' }}</li>
        <li>gatePassed: {{ sceneEval.gatePassed == null ? '-' : sceneEval.gatePassed ? '通过' : '未通过' }}</li>
        <li>generatedAt: {{ sceneEval.generatedAt ?? '-' }}</li>
      </ul>
    </article>

    <div class="two-column-grid">
      <!-- OPS-20：AI 持久化状态 -->
      <article class="panel">
        <div class="panel-row">
          <h4>AI 持久化状态（OPS-20）</h4>
          <button class="admin-button" :disabled="persistenceStatusLoading" @click="loadPersistenceStatus">
            {{ persistenceStatusLoading ? '加载中...' : '查询状态' }}
          </button>
        </div>
        <textarea
          class="admin-input admin-textarea"
          :value="persistenceStatus ? JSON.stringify(persistenceStatus, null, 2) : ''"
          readonly
          placeholder="持久化状态"
        ></textarea>
      </article>

      <!-- OPS-21：查询 AI 持久化数据 -->
      <article class="panel">
        <div class="panel-row">
          <h4>查询持久化数据（OPS-21）</h4>
          <button class="admin-button" :disabled="persistenceQueryLoading" @click="loadPersistenceQuery">
            {{ persistenceQueryLoading ? '加载中...' : '查询数据' }}
          </button>
        </div>
        <textarea
          class="admin-input admin-textarea"
          :value="persistenceQuery ? JSON.stringify(persistenceQuery, null, 2) : ''"
          readonly
          placeholder="持久化查询结果"
        ></textarea>
      </article>
    </div>

    <!-- OPS-22：AI 业务实时流 -->
    <article class="panel">
      <div class="panel-row">
        <h4>AI 业务实时流（OPS-22）</h4>
        <button class="admin-button" :disabled="liveFlowLoading" @click="loadLiveFlowStatus">
          {{ liveFlowLoading ? '加载中...' : '查询实时流' }}
        </button>
      </div>
      <textarea
        class="admin-input admin-textarea"
        :value="liveFlowStatus ? JSON.stringify(liveFlowStatus, null, 2) : ''"
        readonly
        placeholder="业务实时流状态"
      ></textarea>
    </article>
  </section>
</template>

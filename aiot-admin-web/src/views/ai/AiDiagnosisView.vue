<script setup lang="ts">
import { reactive, ref } from 'vue';
import { diagnoseDevice, draftAiRuleDraft, reportAiDiagnosis, searchAiCases, submitAiFeedback } from '@/api/ai';
import { getErrorMessage } from '@/utils/error';
import type {
  AiCaseItem,
  AiDiagnosisResponse,
  AiFeedbackResponse,
  AiRuleDraftResponse
} from '@/types/ai';

const message = ref('');
const messageType = ref<'success' | 'error'>('success');

// AI-01：案例检索
const caseForm = reactive({ sceneType: '', limit: 10 });
const caseLoading = ref(false);
const cases = ref<AiCaseItem[]>([]);

// AI-02：发起诊断
const diagnoseForm = reactive({ deviceId: '', sceneType: '', eventId: '' });
const diagnosing = ref(false);
const diagnosis = ref<AiDiagnosisResponse | null>(null);

// AI-03：生成诊断报告（接收/回执边缘诊断结果）
const reportForm = reactive({ deviceId: '', sceneType: '', eventId: '', diagnosisJson: '' });
const reporting = ref(false);
const reportResult = ref<AiDiagnosisResponse | null>(null);

// AI-04：提交反馈
const feedbackForm = reactive({
  diagnosisId: '',
  feedbackType: '',
  resolutionStatus: '',
  operatorId: '',
  resolutionNote: ''
});
const submittingFeedback = ref(false);
const feedbackResult = ref<AiFeedbackResponse | null>(null);

// AI-05：生成规则草稿
const draftForm = reactive({
  requirement: '',
  deviceId: '',
  eventType: '',
  actionType: '',
  actionPayload: ''
});
const drafting = ref(false);
const draftResult = ref<AiRuleDraftResponse | null>(null);

function setMessage(text: string, type: 'success' | 'error' = 'success') {
  message.value = text;
  messageType.value = type;
}

function pretty(value: unknown) {
  if (value == null) return '';
  try {
    return JSON.stringify(value, null, 2);
  } catch {
    return String(value);
  }
}

// Implements [AI-01]：检索历史诊断案例 GET /api/v1/ai/cases/search
async function searchCases() {
  if (!caseForm.sceneType.trim()) {
    setMessage('sceneType 不能为空', 'error');
    return;
  }
  caseLoading.value = true;
  try {
    cases.value = await searchAiCases(caseForm.sceneType.trim(), caseForm.limit || undefined);
  } catch (error) {
    cases.value = [];
    setMessage(getErrorMessage(error), 'error');
  } finally {
    caseLoading.value = false;
  }
}

// Implements [AI-02]：发起 AI 设备诊断 POST /api/v1/ai/diagnosis
async function runDiagnose() {
  if (!diagnoseForm.deviceId.trim() || !diagnoseForm.sceneType.trim()) {
    setMessage('deviceId 与 sceneType 不能为空', 'error');
    return;
  }
  diagnosing.value = true;
  try {
    diagnosis.value = await diagnoseDevice({
      deviceId: diagnoseForm.deviceId.trim(),
      sceneType: diagnoseForm.sceneType.trim(),
      eventId: diagnoseForm.eventId.trim() || undefined
    });
    setMessage('AI 诊断完成', 'success');
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    diagnosing.value = false;
  }
}

// Implements [AI-03]：生成 AI 诊断报告 POST /api/v1/ai/diagnosis/report
async function submitReport() {
  if (!reportForm.deviceId.trim()) {
    setMessage('deviceId 不能为空', 'error');
    return;
  }
  let parsed: AiDiagnosisResponse | undefined;
  const raw = reportForm.diagnosisJson.trim();
  if (raw) {
    try {
      parsed = JSON.parse(raw) as AiDiagnosisResponse;
    } catch {
      setMessage('diagnosis 必须是合法 JSON 对象', 'error');
      return;
    }
  }
  reporting.value = true;
  try {
    reportResult.value = await reportAiDiagnosis({
      deviceId: reportForm.deviceId.trim(),
      sceneType: reportForm.sceneType.trim() || undefined,
      eventId: reportForm.eventId.trim() || undefined,
      diagnosis: parsed
    });
    setMessage('诊断报告已生成', 'success');
    reportForm.diagnosisJson = '';
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    reporting.value = false;
  }
}

// Implements [AI-04]：提交诊断反馈 POST /api/v1/ai/feedback
async function submitFeedback() {
  if (!feedbackForm.diagnosisId.trim() || !feedbackForm.feedbackType.trim() || !feedbackForm.resolutionStatus.trim()) {
    setMessage('diagnosisId、feedbackType、resolutionStatus 不能为空', 'error');
    return;
  }
  submittingFeedback.value = true;
  try {
    feedbackResult.value = await submitAiFeedback({
      diagnosisId: feedbackForm.diagnosisId.trim(),
      feedbackType: feedbackForm.feedbackType.trim(),
      resolutionStatus: feedbackForm.resolutionStatus.trim(),
      operatorId: feedbackForm.operatorId.trim() || undefined,
      resolutionNote: feedbackForm.resolutionNote.trim() || undefined
    });
    setMessage('反馈提交成功', 'success');
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    submittingFeedback.value = false;
  }
}

// Implements [AI-05]：生成 AI 规则草稿 POST /api/v1/ai/rule-drafts
async function submitDraft() {
  if (!draftForm.requirement.trim()) {
    setMessage('requirement 不能为空', 'error');
    return;
  }
  drafting.value = true;
  try {
    draftResult.value = await draftAiRuleDraft({
      requirement: draftForm.requirement.trim(),
      deviceId: draftForm.deviceId.trim() || undefined,
      eventType: draftForm.eventType.trim() || undefined,
      actionType: draftForm.actionType.trim() || undefined,
      actionPayload: draftForm.actionPayload.trim() || undefined
    });
    setMessage('规则草稿生成成功', 'success');
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    drafting.value = false;
  }
}
</script>

<template>
  <section class="page-section">
    <div class="page-header">
      <div>
        <h3>AI 诊断工作台</h3>
        <p>检索历史案例、发起设备诊断、生成报告、提交反馈并生成规则草稿。</p>
      </div>
    </div>

    <p v-if="message" class="flash" :class="messageType === 'success' ? 'flash-success' : 'flash-error'">
      {{ message }}
    </p>

    <div class="two-column-grid">
      <!-- AI-01 -->
      <article class="panel">
        <h4>案例检索（AI-01）</h4>
        <div class="filter-row">
          <input v-model="caseForm.sceneType" class="admin-input" placeholder="sceneType（必填）" />
          <input v-model.number="caseForm.limit" class="admin-input" type="number" placeholder="limit（1-20）" />
          <button class="admin-button" :disabled="caseLoading" @click="searchCases">
            {{ caseLoading ? '检索中...' : '检索案例' }}
          </button>
        </div>
        <table class="admin-table">
          <thead>
            <tr>
              <th>caseId</th>
              <th>场景</th>
              <th>症状</th>
              <th>根因</th>
              <th>处置</th>
              <th>有效性</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in cases" :key="item.caseId || `${item.sceneType}-${item.createdAt}`">
              <td>{{ item.caseId || '-' }}</td>
              <td>{{ item.sceneType || '-' }}</td>
              <td>{{ item.symptom || '-' }}</td>
              <td>{{ item.rootCause || '-' }}</td>
              <td>{{ item.resolution || '-' }}</td>
              <td>{{ item.effectivenessScore ?? '-' }}</td>
            </tr>
          </tbody>
        </table>
        <p class="table-footer">共 {{ cases.length }} 条案例</p>
      </article>

      <!-- AI-02 -->
      <article class="panel">
        <h4>发起诊断（AI-02）</h4>
        <div class="filter-row">
          <input v-model="diagnoseForm.deviceId" class="admin-input" placeholder="deviceId（必填）" />
          <input v-model="diagnoseForm.sceneType" class="admin-input" placeholder="sceneType（必填）" />
          <input v-model="diagnoseForm.eventId" class="admin-input" placeholder="eventId（可选）" />
          <button class="admin-button" :disabled="diagnosing" @click="runDiagnose">
            {{ diagnosing ? '诊断中...' : '发起诊断' }}
          </button>
        </div>
        <ul v-if="diagnosis" class="snapshot-list">
          <li>诊断ID: {{ diagnosis.diagnosisId || '-' }}</li>
          <li>摘要: {{ diagnosis.summary || '-' }}</li>
          <li>根因分类: {{ diagnosis.rootCauseCategory || '-' }}</li>
          <li>置信度: {{ diagnosis.confidence ?? '-' }}</li>
          <li>风险等级: {{ diagnosis.riskLevel || '-' }}</li>
          <li>可生成规则: {{ diagnosis.ruleDraftable == null ? '-' : diagnosis.ruleDraftable ? '是' : '否' }}</li>
          <li>建议动作: {{ (diagnosis.recommendedActions || []).join('；') || '-' }}</li>
        </ul>
      </article>
    </div>

    <div class="two-column-grid">
      <!-- AI-03 -->
      <article class="panel">
        <h4>生成诊断报告（AI-03）</h4>
        <div class="form-grid">
          <input v-model="reportForm.deviceId" class="admin-input" placeholder="deviceId（必填）" />
          <input v-model="reportForm.sceneType" class="admin-input" placeholder="sceneType（可选）" />
          <input v-model="reportForm.eventId" class="admin-input" placeholder="eventId（可选）" />
          <textarea
            v-model="reportForm.diagnosisJson"
            class="admin-input admin-textarea"
            placeholder="diagnosis（可选 JSON 对象）"
          ></textarea>
        </div>
        <div class="form-actions">
          <button class="admin-button" :disabled="reporting" @click="submitReport">
            {{ reporting ? '生成中...' : '生成诊断报告' }}
          </button>
        </div>
        <textarea
          class="admin-input admin-textarea"
          :value="pretty(reportResult)"
          readonly
          placeholder="报告结果"
        ></textarea>
      </article>

      <!-- AI-04 -->
      <article class="panel">
        <h4>提交反馈（AI-04）</h4>
        <div class="form-grid">
          <input v-model="feedbackForm.diagnosisId" class="admin-input" placeholder="diagnosisId（必填）" />
          <input v-model="feedbackForm.feedbackType" class="admin-input" placeholder="feedbackType（必填）" />
          <input v-model="feedbackForm.resolutionStatus" class="admin-input" placeholder="resolutionStatus（必填）" />
          <input v-model="feedbackForm.operatorId" class="admin-input" placeholder="operatorId（可选）" />
          <textarea
            v-model="feedbackForm.resolutionNote"
            class="admin-input admin-textarea"
            placeholder="resolutionNote（可选）"
          ></textarea>
        </div>
        <div class="form-actions">
          <button class="admin-button" :disabled="submittingFeedback" @click="submitFeedback">
            {{ submittingFeedback ? '提交中...' : '提交反馈' }}
          </button>
        </div>
        <ul v-if="feedbackResult" class="snapshot-list">
          <li>accepted: {{ feedbackResult.accepted == null ? '-' : feedbackResult.accepted ? '是' : '否' }}</li>
          <li>feedbackId: {{ feedbackResult.feedbackId || '-' }}</li>
          <li>caseId: {{ feedbackResult.caseId || '-' }}</li>
          <li>message: {{ feedbackResult.message || '-' }}</li>
        </ul>
      </article>
    </div>

    <!-- AI-05 -->
    <article class="panel">
      <h4>生成规则草稿（AI-05）</h4>
      <div class="form-grid">
        <input v-model="draftForm.requirement" class="admin-input" placeholder="requirement（必填，自然语言需求）" />
        <input v-model="draftForm.deviceId" class="admin-input" placeholder="deviceId（可选）" />
        <input v-model="draftForm.eventType" class="admin-input" placeholder="eventType（可选）" />
        <input v-model="draftForm.actionType" class="admin-input" placeholder="actionType（可选）" />
        <input v-model="draftForm.actionPayload" class="admin-input" placeholder="actionPayload（可选）" />
      </div>
      <div class="form-actions">
        <button class="admin-button" :disabled="drafting" @click="submitDraft">
          {{ drafting ? '生成中...' : '生成规则草稿' }}
        </button>
      </div>
      <ul v-if="draftResult" class="snapshot-list">
        <li>ruleId: {{ draftResult.ruleId || '-' }}</li>
        <li>conditionEventType: {{ draftResult.conditionEventType || '-' }}</li>
        <li>conditionDeviceId: {{ draftResult.conditionDeviceId || '-' }}</li>
        <li>actionType: {{ draftResult.actionType || '-' }}</li>
        <li>actionPayload: {{ draftResult.actionPayload || '-' }}</li>
        <li>status: {{ draftResult.status || '-' }}</li>
      </ul>
    </article>
  </section>
</template>

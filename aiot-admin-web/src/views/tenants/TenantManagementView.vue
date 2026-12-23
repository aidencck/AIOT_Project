<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import {
  addTenantMember,
  createTenant,
  deleteTenant,
  getTenant,
  getTenantBilling,
  getTenantMembers,
  getTenants,
  removeTenantMember,
  selfServiceCreateTenant,
  switchTenant,
  updateTenant,
  updateTenantMemberRole
} from '@/api/tenants';
import { useAuthStore } from '@/stores/auth';
import { getErrorMessage } from '@/utils/error';
import type { TenantBillingResp, TenantMemberResp, TenantResp } from '@/types/tenants';

interface MemberForm {
  userId: string;
  role: number;
}

const authStore = useAuthStore();
const loading = ref(false);
const submitting = ref(false);
const tenantActing = ref('');
const savingEditId = ref('');
const memberActing = ref('');
const roleActingId = ref('');
const switchingId = ref('');
const detailId = ref('');
const detailLoading = ref(false);
const detail = ref<TenantResp | null>(null);
const members = ref<TenantMemberResp[]>([]);
const tenants = ref<TenantResp[]>([]);
const editOpen = reactive<Record<string, boolean>>({});
const editForms = reactive<Record<string, { name: string; status: number }>>({});
const message = ref('');
const messageType = ref<'success' | 'error'>('success');

const createForm = reactive({
  name: ''
});

// ACC-17：租户自助开通（登录态，无需平台管理员）
const selfForm = reactive({
  name: ''
});
const selfSubmitting = ref(false);

const memberForm = reactive<MemberForm>({
  userId: '',
  role: 3
});

// 商业化计费/用量：默认账期取当前月 YYYY-MM
function currentPeriod() {
  const now = new Date();
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
}

const billingForm = reactive({
  tenantId: '',
  period: currentPeriod()
});
const billingLoading = ref(false);
const billing = ref<TenantBillingResp | null>(null);

async function queryBilling() {
  const tenantId = billingForm.tenantId.trim();
  const period = billingForm.period.trim();
  if (!tenantId) {
    setMessage('请填写租户ID', 'error');
    return;
  }
  if (!/^\d{4}-\d{2}$/.test(period)) {
    setMessage('账期格式应为 YYYY-MM', 'error');
    return;
  }
  billingLoading.value = true;
  try {
    billing.value = await getTenantBilling(tenantId, period);
  } catch (error) {
    billing.value = null;
    setMessage(getErrorMessage(error), 'error');
  } finally {
    billingLoading.value = false;
  }
}

// 1 OWNER 2 ADMIN 3 MEMBER
function roleLabel(role?: number) {
  switch (role) {
    case 1:
      return '拥有者';
    case 2:
      return '管理员';
    case 3:
      return '成员';
    default:
      return role == null ? '-' : String(role);
  }
}

// status 1 启用 0 停用
function statusLabel(status?: number) {
  switch (status) {
    case 1:
      return '启用';
    case 0:
      return '停用';
    default:
      return status == null ? '-' : String(status);
  }
}

function setMessage(text: string, type: 'success' | 'error' = 'success') {
  message.value = text;
  messageType.value = type;
}

async function loadTenants() {
  loading.value = true;
  try {
    tenants.value = await getTenants();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    loading.value = false;
  }
}

async function submit() {
  if (!createForm.name.trim()) {
    setMessage('租户名称不能为空', 'error');
    return;
  }
  submitting.value = true;
  try {
    await createTenant({ name: createForm.name.trim() });
    setMessage('租户创建成功', 'success');
    createForm.name = '';
    await loadTenants();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    submitting.value = false;
  }
}

// Implements [ACC-17]：租户自助开通 POST /api/v1/tenants/self-service
async function submitSelf() {
  if (!selfForm.name.trim()) {
    setMessage('租户名称不能为空', 'error');
    return;
  }
  selfSubmitting.value = true;
  try {
    const tenantId = await selfServiceCreateTenant({ name: selfForm.name.trim() });
    setMessage(`租户自助开通成功：${tenantId}`, 'success');
    selfForm.name = '';
    await loadTenants();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    selfSubmitting.value = false;
  }
}

function openEdit(tenant: TenantResp) {
  editForms[tenant.id] = {
    name: tenant.name || '',
    status: tenant.status ?? 1
  };
  editOpen[tenant.id] = !editOpen[tenant.id];
}

async function submitEdit(tenant: TenantResp) {
  const form = editForms[tenant.id];
  if (!form || !form.name.trim()) {
    setMessage('租户名称不能为空', 'error');
    return;
  }
  savingEditId.value = tenant.id;
  try {
    await updateTenant(tenant.id, { name: form.name.trim(), status: form.status });
    setMessage('租户信息已更新', 'success');
    editOpen[tenant.id] = false;
    await loadTenants();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    savingEditId.value = '';
  }
}

async function removeTenant(tenant: TenantResp) {
  if (!window.confirm(`确定删除租户「${tenant.name || tenant.id}」吗？`)) return;
  tenantActing.value = tenant.id;
  try {
    await deleteTenant(tenant.id);
    setMessage('租户删除成功', 'success');
    if (detailId.value === tenant.id) closeDetail();
    await loadTenants();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    tenantActing.value = '';
  }
}

async function switchCurrentTenant(tenant: TenantResp) {
  switchingId.value = tenant.id;
  try {
    const resp = await switchTenant(tenant.id);
    if (resp?.token) {
      authStore.setSession({
        token: resp.token,
        userId: authStore.user.userId,
        globalUserId: authStore.user.globalUserId,
        nickname: authStore.user.nickname
      });
    }
    setMessage(`已切换为租户「${tenant.name || tenant.id}」`, 'success');
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    switchingId.value = '';
  }
}

async function openDetail(tenantId: string) {
  detailId.value = tenantId;
  // 复用列表选中租户作为账单查询目标
  billingForm.tenantId = tenantId;
  detailLoading.value = true;
  try {
    detail.value = await getTenant(tenantId);
    members.value = await getTenantMembers(tenantId);
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    detailLoading.value = false;
  }
}

function closeDetail() {
  detailId.value = '';
  detail.value = null;
  members.value = [];
  memberForm.userId = '';
  memberForm.role = 3;
}

async function addMember() {
  if (!detailId.value) return;
  if (!memberForm.userId.trim()) {
    setMessage('请填写用户ID', 'error');
    return;
  }
  memberActing.value = detailId.value;
  try {
    await addTenantMember(detailId.value, { userId: memberForm.userId.trim(), role: memberForm.role });
    setMessage('成员添加成功', 'success');
    memberForm.userId = '';
    memberForm.role = 3;
    members.value = await getTenantMembers(detailId.value);
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    memberActing.value = '';
  }
}

async function removeMember(userId: string) {
  if (!detailId.value) return;
  if (!window.confirm(`确定移除成员「${userId}」吗？`)) return;
  memberActing.value = detailId.value;
  try {
    await removeTenantMember(detailId.value, userId);
    setMessage('成员移除成功', 'success');
    members.value = await getTenantMembers(detailId.value);
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    memberActing.value = '';
  }
}

async function updateRole(member: TenantMemberResp, role: number) {
  if (!detailId.value || member.role === role) return;
  roleActingId.value = `${detailId.value}:${member.userId}`;
  try {
    await updateTenantMemberRole(detailId.value, member.userId, { role });
    setMessage(`成员 ${member.roleName || member.userId} 角色已更新`, 'success');
    members.value = await getTenantMembers(detailId.value);
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    roleActingId.value = '';
  }
}

function onRoleChange(member: TenantMemberResp, event: Event) {
  const value = Number((event.target as HTMLSelectElement).value);
  void updateRole(member, value);
}

onMounted(() => {
  void loadTenants();
});
</script>

<template>
  <section class="page-section">
    <div class="page-header">
      <div>
        <h3>租户管理</h3>
        <p>管理租户、成员与角色，并支持切换当前租户。</p>
      </div>
      <button class="admin-button" :disabled="loading" @click="loadTenants">
        {{ loading ? '加载中...' : '刷新' }}
      </button>
    </div>

    <p v-if="message" class="flash" :class="messageType === 'success' ? 'flash-success' : 'flash-error'">
      {{ message }}
    </p>

    <article class="panel">
      <h4>新建租户</h4>
      <div class="filter-row">
        <input v-model="createForm.name" class="admin-input" placeholder="租户名称（必填）" />
        <button class="admin-button" :disabled="submitting" @click="submit">
          {{ submitting ? '创建中...' : '新建租户' }}
        </button>
      </div>

      <!-- ACC-17：租户自助开通（SaaS 自助注册，登录态即可） -->
      <h4 class="form-row">租户自助开通</h4>
      <div class="filter-row">
        <input v-model="selfForm.name" class="admin-input" placeholder="租户名称（必填）" />
        <button class="admin-button" :disabled="selfSubmitting" @click="submitSelf">
          {{ selfSubmitting ? '开通中...' : '自助开通' }}
        </button>
        <small class="table-footer">POST /api/v1/tenants/self-service（无需平台管理员）</small>
      </div>

      <table class="admin-table">
        <thead>
          <tr>
            <th>租户ID</th>
            <th>名称</th>
            <th>状态</th>
            <th>创建时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <template v-for="tenant in tenants" :key="tenant.id">
            <tr>
              <td>{{ tenant.id }}</td>
              <td>{{ tenant.name || '-' }}</td>
              <td>{{ statusLabel(tenant.status) }}</td>
              <td>{{ tenant.createTime || '-' }}</td>
              <td class="action-cell">
                <button
                  class="admin-button admin-button-secondary"
                  :disabled="detailLoading && detailId === tenant.id"
                  @click="openDetail(tenant.id)"
                >
                  {{ detailLoading && detailId === tenant.id ? '加载中...' : '查看详情' }}
                </button>
                <button class="admin-button" @click="openEdit(tenant)">编辑</button>
                <button
                  class="admin-button admin-button-secondary"
                  :disabled="tenantActing === tenant.id"
                  @click="removeTenant(tenant)"
                >
                  {{ tenantActing === tenant.id ? '删除中...' : '删除' }}
                </button>
                <button
                  class="admin-button"
                  :disabled="switchingId === tenant.id"
                  @click="switchCurrentTenant(tenant)"
                >
                  {{ switchingId === tenant.id ? '切换中...' : '切换为当前租户' }}
                </button>
              </td>
            </tr>
            <tr v-if="editOpen[tenant.id]">
              <td colspan="5">
                <div class="filter-row">
                  <input v-model="editForms[tenant.id].name" class="admin-input" placeholder="租户名称" />
                  <select v-model.number="editForms[tenant.id].status" class="admin-input">
                    <option :value="1">启用</option>
                    <option :value="0">停用</option>
                  </select>
                  <button
                    class="admin-button"
                    :disabled="savingEditId === tenant.id"
                    @click="submitEdit(tenant)"
                  >
                    {{ savingEditId === tenant.id ? '保存中...' : '保存' }}
                  </button>
                </div>
              </td>
            </tr>
          </template>
        </tbody>
      </table>
      <p class="table-footer">共 {{ tenants.length }} 个租户</p>
    </article>

    <!-- 商业化计费/用量：GET /api/v1/tenants/{tenantId}/billing?period=YYYY-MM -->
    <article class="panel">
      <h4>用量与账单</h4>
      <div class="filter-row">
        <input v-model="billingForm.tenantId" class="admin-input" placeholder="租户ID（查询账单）" />
        <input v-model="billingForm.period" class="admin-input" placeholder="账期（YYYY-MM）" />
        <button class="admin-button" :disabled="billingLoading" @click="queryBilling">
          {{ billingLoading ? '查询中...' : '查询账单' }}
        </button>
        <small class="table-footer">GET /api/v1/tenants/{tenantId}/billing?period=YYYY-MM</small>
      </div>

      <p v-if="billingLoading" class="table-footer">账单加载中...</p>
      <template v-else-if="billing">
        <table class="admin-table">
          <thead>
            <tr>
              <th>指标</th>
              <th>用量</th>
              <th>单价</th>
              <th>金额</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in billing.items" :key="item.metricKey">
              <td>{{ item.metricKey }}</td>
              <td>{{ item.quantity }}</td>
              <td>{{ item.unitPrice }}</td>
              <td>{{ item.amount }}</td>
            </tr>
            <tr v-if="!billing.items || billing.items.length === 0">
              <td colspan="4">暂无用量数据</td>
            </tr>
          </tbody>
        </table>
        <p class="table-footer">
          账期 {{ billing.period }} · 币种 {{ billing.currency }} · 合计 {{ billing.totalAmount }}
        </p>
      </template>
      <p v-else class="table-footer">请输入租户ID与账期后查询用量账单。</p>
    </article>

    <!-- ACC-13/14/15/16：租户详情 · 成员列表 · 增删成员 · 变更角色 -->
    <article v-if="detailId" class="panel">
      <div class="panel-row">
        <h4>租户详情 · {{ detail?.name || detailId }}</h4>
        <div class="action-cell">
          <button
            class="admin-button admin-button-secondary"
            :disabled="detailLoading"
            @click="openDetail(detailId)"
          >
            {{ detailLoading ? '加载中...' : '刷新详情' }}
          </button>
          <button class="admin-button admin-button-secondary" @click="closeDetail">关闭</button>
        </div>
      </div>

      <div class="form-grid">
        <input class="admin-input" :value="detail?.id || detailId" readonly placeholder="租户ID" />
        <input class="admin-input" :value="detail?.name || '-'" readonly placeholder="名称" />
        <input class="admin-input" :value="statusLabel(detail?.status)" readonly placeholder="状态" />
        <input class="admin-input" :value="detail?.createTime || '-'" readonly placeholder="创建时间" />
      </div>

      <h4 class="form-row">成员管理</h4>
      <div class="filter-row">
        <input v-model="memberForm.userId" class="admin-input" placeholder="成员 userId" />
        <select v-model.number="memberForm.role" class="admin-input">
          <option :value="1">拥有者</option>
          <option :value="2">管理员</option>
          <option :value="3">成员</option>
        </select>
        <button class="admin-button" :disabled="memberActing === detailId" @click="addMember">
          {{ memberActing === detailId ? '添加中...' : '添加成员' }}
        </button>
      </div>

      <table class="admin-table">
        <thead>
          <tr>
            <th>用户ID</th>
            <th>角色</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="member in members" :key="member.id || member.userId">
            <td>{{ member.userId }}</td>
            <td>{{ member.roleName || roleLabel(member.role) }}</td>
            <td class="action-cell">
              <select
                class="admin-input"
                :value="member.role"
                :disabled="roleActingId === `${detailId}:${member.userId}`"
                @change="onRoleChange(member, $event)"
              >
                <option :value="1">拥有者</option>
                <option :value="2">管理员</option>
                <option :value="3">成员</option>
              </select>
              <button
                class="admin-button admin-button-secondary"
                :disabled="memberActing === detailId"
                @click="removeMember(member.userId)"
              >
                移除
              </button>
            </td>
          </tr>
        </tbody>
      </table>
      <p class="table-footer">共 {{ members.length }} 名成员</p>
    </article>
  </section>
</template>

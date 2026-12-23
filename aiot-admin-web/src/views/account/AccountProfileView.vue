<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { changeMyPassword, deactivateMyAccount, getMyProfile, updateMyProfile } from '@/api/auth';
import { useAuthStore } from '@/stores/auth';
import { getErrorMessage } from '@/utils/error';
import type { UserProfileResp } from '@/types/auth';

const router = useRouter();
const authStore = useAuthStore();

const loading = ref(false);
const savingProfile = ref(false);
const savingPassword = ref(false);
const deactivating = ref(false);
const profile = ref<UserProfileResp | null>(null);
const message = ref('');
const messageType = ref<'success' | 'error'>('success');

const profileForm = reactive({
  nickname: '',
  phone: ''
});

const passwordForm = reactive({
  oldPassword: '',
  newPassword: ''
});

function setMessage(text: string, type: 'success' | 'error' = 'success') {
  message.value = text;
  messageType.value = type;
}

// Implements [ACC-03]：查看当前用户资料 GET /api/v1/users/me
async function loadProfile() {
  loading.value = true;
  try {
    const resp = await getMyProfile();
    profile.value = resp;
    profileForm.nickname = resp.nickname || '';
    profileForm.phone = resp.phone || '';
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    loading.value = false;
  }
}

// Implements [ACC-04]：更新当前用户资料 PUT /api/v1/users/me
async function submitProfile() {
  savingProfile.value = true;
  try {
    await updateMyProfile({
      nickname: profileForm.nickname.trim() || undefined,
      phone: profileForm.phone.trim() || undefined
    });
    setMessage('资料更新成功', 'success');
    await loadProfile();
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    savingProfile.value = false;
  }
}

// Implements [ACC-06]：修改当前用户密码 PUT /api/v1/users/me/password
async function submitPassword() {
  if (!passwordForm.oldPassword || !passwordForm.newPassword) {
    setMessage('原密码与新密码均不能为空', 'error');
    return;
  }
  savingPassword.value = true;
  try {
    await changeMyPassword({
      oldPassword: passwordForm.oldPassword,
      newPassword: passwordForm.newPassword
    });
    setMessage('密码修改成功', 'success');
    passwordForm.oldPassword = '';
    passwordForm.newPassword = '';
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    savingPassword.value = false;
  }
}

// Implements [ACC-05]：注销当前用户账号 DELETE /api/v1/users/me
async function deactivate() {
  if (!window.confirm('确定注销当前账号吗？注销后需重新注册。')) return;
  deactivating.value = true;
  try {
    await deactivateMyAccount();
    authStore.clearSession();
    await router.push('/auth/login');
  } catch (error) {
    setMessage(getErrorMessage(error), 'error');
  } finally {
    deactivating.value = false;
  }
}

onMounted(() => {
  void loadProfile();
});
</script>

<template>
  <section class="page-section">
    <div class="page-header">
      <div>
        <h3>个人资料</h3>
        <p>查看与维护当前登录账号的资料、密码与注销状态。</p>
      </div>
      <button class="admin-button" :disabled="loading" @click="loadProfile">
        {{ loading ? '加载中...' : '刷新资料' }}
      </button>
    </div>

    <p v-if="message" class="flash" :class="messageType === 'success' ? 'flash-success' : 'flash-error'">
      {{ message }}
    </p>

    <div class="two-column-grid">
      <article class="panel">
        <h4>账号信息</h4>
        <ul class="snapshot-list">
          <li>用户ID: {{ profile?.userId || '-' }}</li>
          <li>全局用户ID: {{ profile?.globalUserId || '-' }}</li>
          <li>昵称: {{ profile?.nickname || '-' }}</li>
          <li>手机号: {{ profile?.phone || '-' }}</li>
        </ul>

        <h4 class="form-row">更新资料</h4>
        <div class="filter-row">
          <input v-model="profileForm.nickname" class="admin-input" placeholder="昵称" />
          <input v-model="profileForm.phone" class="admin-input" placeholder="手机号" />
          <button class="admin-button" :disabled="savingProfile" @click="submitProfile">
            {{ savingProfile ? '保存中...' : '保存资料' }}
          </button>
        </div>
      </article>

      <article class="panel">
        <h4>修改密码</h4>
        <div class="filter-row">
          <input
            v-model="passwordForm.oldPassword"
            class="admin-input"
            type="password"
            placeholder="原密码"
          />
          <input
            v-model="passwordForm.newPassword"
            class="admin-input"
            type="password"
            placeholder="新密码"
          />
          <button class="admin-button" :disabled="savingPassword" @click="submitPassword">
            {{ savingPassword ? '提交中...' : '修改密码' }}
          </button>
        </div>

        <h4 class="form-row">注销账号</h4>
        <div class="filter-row">
          <button class="admin-button admin-button-secondary" :disabled="deactivating" @click="deactivate">
            {{ deactivating ? '注销中...' : '注销当前账号' }}
          </button>
          <small class="table-footer">DELETE /api/v1/users/me，注销后退出登录</small>
        </div>
      </article>
    </div>
  </section>
</template>

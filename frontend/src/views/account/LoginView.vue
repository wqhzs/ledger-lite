<script setup lang="ts">
import { ElButton, ElFormItem, ElInput } from 'element-plus'
import 'element-plus/es/components/input/style/css'
import { computed, onUnmounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { loginAccount } from '../../api/accounts'
import type { LoginRequest } from '../../api/accounts'
import { getApiError } from '../../api/client'
import AuthForm from '../../components/AuthForm.vue'
import PasswordInput from '../../components/PasswordInput.vue'
import { useSessionStore } from '../../stores/session'

const router = useRouter()
const session = useSessionStore()
const form = reactive<LoginRequest>({ accountName: '', password: '' })
const errors = reactive({ accountName: '', password: '' })
const submitError = ref('')
const submitting = ref(false)
const lockedAccount = ref('')
const remainingSeconds = ref(0)
const isLocked = computed(() => remainingSeconds.value > 0 && lockedAccount.value === form.accountName.toLowerCase())
const remainingTime = computed(() => remainingSeconds.value >= 60
  ? `${Math.ceil(remainingSeconds.value / 60)} 分钟`
  : `${remainingSeconds.value} 秒`)
let countdown: number | undefined

function startCountdown(accountName: string, seconds: number) {
  window.clearInterval(countdown)
  lockedAccount.value = accountName.toLowerCase()
  remainingSeconds.value = seconds
  const deadline = performance.now() + seconds * 1000
  // 按截止时间计算，切换标签页后倒计时也会赶上真实时间。
  countdown = window.setInterval(() => {
    remainingSeconds.value = Math.max(0, Math.ceil((deadline - performance.now()) / 1000))
    if (remainingSeconds.value === 0) window.clearInterval(countdown)
  }, 1000)
}

onUnmounted(() => window.clearInterval(countdown))

function showLoginError(error: unknown, accountName: string) {
  const apiError = getApiError(error)
  const response = apiError?.data
  if (response?.code === 'ACCOUNT_LOCKED') {
    const seconds = Number(apiError?.headers['retry-after'])
    if (Number.isSafeInteger(seconds) && seconds > 0) {
      startCountdown(accountName, seconds)
      return
    }
  }
  if (response?.code === 'ACCOUNT_NOT_FOUND' || response?.code === 'ACCOUNT_UNAVAILABLE') {
    errors.accountName = response.message
  } else if (response?.code === 'INVALID_PASSWORD') {
    errors.password = response.message
  } else if (response?.code === 'CSRF_INVALID') {
    submitError.value = '安全凭证已失效，请重新点击登录。'
  } else {
    submitError.value = response?.message || '登录暂未完成，请检查连接后重试。'
  }
}

async function submit() {
  if (submitting.value || isLocked.value) return

  submitError.value = ''
  errors.accountName = /^[A-Za-z0-9_]{4,20}$/.test(form.accountName)
    ? '' : '请输入 4–20 位英文字母、数字或下划线'
  const length = [...form.password].length
  errors.password = length >= 8 && length <= 20 ? '' : '请输入 8–20 个字符'
  if (errors.accountName || errors.password) return

  const credentials = { ...form }
  submitting.value = true
  try {
    session.account = await loginAccount(credentials)
    form.password = ''
    if (router.currentRoute.value.name === 'login') {
      await router.replace({ name: 'ledgers' })
    }
  } catch (error) {
    if (router.currentRoute.value.name === 'login') showLoginError(error, credentials.accountName)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AuthForm class="auth-form login-form" :disabled="submitting" @submit="submit">
    <ElFormItem label="账号名称" for="login-account-name" :error="errors.accountName">
      <ElInput
        id="login-account-name"
        v-model="form.accountName"
        autocomplete="username"
        maxlength="20"
        @input="errors.accountName = ''; errors.password = ''; submitError = ''"
      />
    </ElFormItem>
    <ElFormItem class="last-field" label="密码" for="login-password" :error="errors.password">
      <PasswordInput
        id="login-password"
        v-model="form.password"
        label="密码"
        autocomplete="current-password"
        :disabled="submitting"
        @input="errors.password = ''; submitError = ''"
      />
    </ElFormItem>
    <p v-if="isLocked" class="submit-error" role="status">账号已锁定，请在 {{ remainingTime }}后重试。</p>
    <p v-else-if="submitError" class="submit-error" role="alert">{{ submitError }}</p>
    <ElButton class="submit auth-action" type="primary" native-type="submit" :loading="submitting" :disabled="isLocked">登录</ElButton>
  </AuthForm>
</template>

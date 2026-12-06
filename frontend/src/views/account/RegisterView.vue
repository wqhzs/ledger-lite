<script setup lang="ts">
import { ElButton, ElFormItem, ElInput } from 'element-plus'
import 'element-plus/es/components/input/style/css'
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { registerAccount } from '../../api/accounts'
import type { RegistrationRequest } from '../../api/accounts'
import { getApiError } from '../../api/client'
import AuthForm from '../../components/AuthForm.vue'
import PasswordInput from '../../components/PasswordInput.vue'
import { useSessionStore } from '../../stores/session'

const router = useRouter()
const session = useSessionStore()
const emptyFields: RegistrationRequest = { accountName: '', password: '', passwordConfirmation: '' }
const form = reactive<RegistrationRequest>({ ...emptyFields })
const errors = reactive({ ...emptyFields })
const submitError = ref('')
const submitting = ref(false)

function validate() {
  Object.assign(errors, emptyFields)
  if (!/^[A-Za-z0-9_]{4,20}$/.test(form.accountName)) {
    errors.accountName = '请输入 4–20 位英文字母、数字或下划线'
  }
  // 与后端一致，按 Unicode 码点计算密码长度。
  const passwordLength = [...form.password].length
  if (passwordLength < 8 || passwordLength > 20) {
    errors.password = '请输入 8–20 个字符'
  } else if (!/[A-Za-z]/.test(form.password) || !/[0-9]/.test(form.password)) {
    errors.password = '密码须包含英文字母和数字'
  }
  if (!form.passwordConfirmation) {
    errors.passwordConfirmation = '请再次输入密码'
  } else if (form.passwordConfirmation !== form.password) {
    errors.passwordConfirmation = '两次输入的密码不一致'
  }
  return Object.values(errors).every((error) => !error)
}

function isRegistrationField(field: string): field is keyof RegistrationRequest {
  return Object.hasOwn(emptyFields, field)
}

function showSubmitError(error: unknown) {
  const response = getApiError(error)?.data
  // 将后端字段错误放到相应输入框下方，其他错误显示在提交按钮上方。
  let hasFieldError = false
  if (Array.isArray(response?.errors)) {
    for (const { field, message } of response.errors) {
      if (isRegistrationField(field)) {
        errors[field] = message
        hasFieldError = true
      }
    }
  }
  if (response?.code === 'CSRF_INVALID') {
    submitError.value = '安全凭证已失效，请重新点击注册。'
  } else if (!hasFieldError) {
    submitError.value = response?.message || '注册暂未完成，请检查连接后重试。'
  }
}

async function submit() {
  if (submitting.value) return
  submitError.value = ''
  if (!validate()) return

  submitting.value = true
  try {
    session.account = await registerAccount({ ...form })
    form.password = ''
    form.passwordConfirmation = ''
    // 如果等待请求期间已经离开注册页，避免响应回来后打断当前操作。
    if (router.currentRoute.value.name === 'register') {
      await router.replace({ name: 'ledgers' })
    }
  } catch (error) {
    showSubmitError(error)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <AuthForm class="auth-form register-form" :disabled="submitting" @submit="submit">
    <ElFormItem label="账号名称" for="register-account-name" :error="errors.accountName">
      <ElInput
        id="register-account-name"
        v-model="form.accountName"
        autocomplete="username"
        maxlength="20"
        placeholder="4–20 位英文字母、数字或下划线"
        @input="errors.accountName = ''"
      />
    </ElFormItem>
    <ElFormItem label="密码" for="register-password" :error="errors.password">
      <PasswordInput
        id="register-password"
        v-model="form.password"
        label="密码"
        autocomplete="new-password"
        placeholder="8–20 个字符，含英文字母和数字"
        :disabled="submitting"
        @input="errors.password = ''; errors.passwordConfirmation = ''"
      />
    </ElFormItem>
    <ElFormItem
      class="last-field"
      label="确认密码"
      for="register-password-confirmation"
      :error="errors.passwordConfirmation"
    >
      <PasswordInput
        id="register-password-confirmation"
        v-model="form.passwordConfirmation"
        label="确认密码"
        autocomplete="new-password"
        :disabled="submitting"
        @input="errors.passwordConfirmation = ''"
      />
    </ElFormItem>
    <p v-if="submitError" class="submit-error" role="alert">{{ submitError }}</p>
    <ElButton class="submit auth-action" type="primary" native-type="submit" :loading="submitting">注册并登录</ElButton>
  </AuthForm>
</template>

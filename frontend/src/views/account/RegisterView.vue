<script setup>
import { ElButton, ElForm, ElFormItem, ElInput } from 'element-plus'
import 'element-plus/es/components/form/style/css'
import 'element-plus/es/components/form-item/style/css'
import 'element-plus/es/components/input/style/css'
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { registerAccount } from '../../api/accounts'
import PasswordInput from '../../components/PasswordInput.vue'
import { useSessionStore } from '../../stores/session'

const router = useRouter()
const session = useSessionStore()
const form = reactive({ accountName: '', password: '', passwordConfirmation: '' })
const errors = reactive({ accountName: '', password: '', passwordConfirmation: '' })
const submitError = ref('')
const submitting = ref(false)

function validate() {
  for (const field of Object.keys(errors)) {
    errors[field] = ''
  }
  if (!/^[A-Za-z0-9_]{4,20}$/.test(form.accountName)) {
    errors.accountName = '请输入 4–20 位英文字母、数字或下划线'
  }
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

function showSubmitError(error) {
  const response = error.response?.data
  let hasFieldError = false
  if (Array.isArray(response?.errors)) {
    for (const { field, message } of response.errors) {
      if (Object.hasOwn(errors, field)) {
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
  <ElForm class="register-form" label-position="left" label-width="72px" :disabled="submitting" @submit.prevent="submit">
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
      class="confirmation-field"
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
    <ElButton class="submit" type="primary" native-type="submit" :loading="submitting">注册并登录</ElButton>
  </ElForm>
</template>

<style scoped>
.register-form {
  --register-input-height: 43px;
}

.register-form :deep(.el-form-item) {
  --el-form-item-margin-bottom: 26px;
}

.register-form :deep(.confirmation-field) {
  --el-form-item-margin-bottom: 30px;
}

.register-form :deep(.el-form-item__label) {
  height: var(--register-input-height);
  line-height: var(--register-input-height);
  white-space: nowrap;
}

.register-form :deep(.el-form-item__error) {
  position: static;
  flex: 0 0 100%;
  padding-top: 6px;
  line-height: 1.4;
}

.register-form :deep(.el-input) {
  --el-input-height: var(--register-input-height);
  --el-input-border-radius: 8px;
  font-size: 16px;
}

.submit-error {
  margin: 0 0 12px;
  color: #a12737;
  font-size: 14px;
}

.submit {
  width: 100%;
  margin: 0 0 16px;
}
</style>

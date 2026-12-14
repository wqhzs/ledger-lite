<script setup lang="ts">
import { ElAlert, ElButton, ElDialog, ElForm, ElFormItem, ElMessage } from 'element-plus'
import 'element-plus/es/components/form/style/css'
import 'element-plus/es/components/form-item/style/css'
import 'element-plus/es/components/message/style/css'
import { reactive, ref } from 'vue'
import { cancelAccount, changePassword } from '../../api/accounts'
import type { ChangePasswordRequest } from '../../api/accounts'
import { getApiError } from '../../api/client'
import PasswordInput from '../../components/PasswordInput.vue'
import { sessionChannel, useSessionStore } from '../../stores/session'

const session = useSessionStore()
const emptyFields: ChangePasswordRequest = { currentPassword: '', newPassword: '', newPasswordConfirmation: '' }
const form = reactive({ ...emptyFields })
const errors = reactive({ ...emptyFields })
const dialogOpen = ref(false)
const cancelling = ref(false)
const submitting = ref(false)
const submitError = ref('')

function clearForm() {
  Object.assign(form, emptyFields)
  Object.assign(errors, emptyFields)
  submitError.value = ''
}

function openDialog(cancellation: boolean) {
  clearForm()
  cancelling.value = cancellation
  dialogOpen.value = true
}

function validate() {
  Object.assign(errors, emptyFields)
  // 与后端一致，按 Unicode 码点计数，保留密码的原始输入。
  const currentLength = [...form.currentPassword].length
  if (currentLength < 8 || currentLength > 20) {
    errors.currentPassword = '请输入 8–20 个字符'
  }
  if (!cancelling.value) {
    const newLength = [...form.newPassword].length
    if (newLength < 8 || newLength > 20) {
      errors.newPassword = '请输入 8–20 个字符'
    } else if (!/[A-Za-z]/.test(form.newPassword) || !/[0-9]/.test(form.newPassword)) {
      errors.newPassword = '密码须包含英文字母和数字'
    }
    if (!form.newPasswordConfirmation) {
      errors.newPasswordConfirmation = '请再次输入新密码'
    } else if (form.newPasswordConfirmation !== form.newPassword) {
      errors.newPasswordConfirmation = '两次输入的密码不一致'
    }
  }
  return Object.values(errors).every((error) => !error)
}

function showSubmitError(error: unknown) {
  const response = getApiError(error)?.data
  if (response?.code === 'CURRENT_PASSWORD_INVALID') {
    errors.currentPassword = response.message
    return
  }
  let hasFieldError = false
  for (const { field, message } of response?.errors ?? []) {
    if (Object.hasOwn(emptyFields, field)) {
      errors[field as keyof ChangePasswordRequest] = message
      hasFieldError = true
    }
  }
  if (response?.code === 'CSRF_INVALID') {
    submitError.value = '安全凭证已失效，请重新提交。'
  } else if (!hasFieldError) {
    submitError.value = response?.message || '操作失败，请检查连接后重试。'
  }
}

async function submit() {
  if (submitting.value) return
  submitError.value = ''
  if (!validate()) return

  submitting.value = true
  try {
    if (cancelling.value) {
      await cancelAccount(form.currentPassword)
      session.clear()
      sessionChannel.postMessage('logout')
      ElMessage.success({ message: '账号已注销', placement: 'top' })
    } else {
      await changePassword({ ...form })
      ElMessage.success({ message: '密码已修改', placement: 'top' })
    }
    clearForm()
    dialogOpen.value = false
  } catch (error) {
    showSubmitError(error)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="account-settings">
    <section class="settings-panel" aria-labelledby="account-info-title">
      <h2 id="account-info-title">账号信息</h2>
      <dl class="account-info">
        <dt>账号名称</dt>
        <dd>{{ session.account?.accountName }}</dd>
      </dl>
    </section>

    <section class="settings-panel" aria-labelledby="account-security-title">
      <h2 id="account-security-title">安全设置</h2>
      <ElButton @click="openDialog(false)">修改密码</ElButton>
    </section>

    <section class="settings-panel danger-panel" aria-labelledby="account-danger-title">
      <h2 id="account-danger-title">危险操作</h2>
      <p>注销后账号立即停用，且不可撤销。账号与数据保留 30 天。</p>
      <ElButton type="danger" plain @click="openDialog(true)">注销账号</ElButton>
    </section>

    <ElDialog
      v-model="dialogOpen"
      :title="cancelling ? '注销账号' : '修改密码'"
      width="min(420px, calc(100vw - 32px))"
      align-center
      destroy-on-close
      :close-on-click-modal="!submitting"
      :close-on-press-escape="!submitting"
      :show-close="!submitting"
      @closed="clearForm"
    >
      <p v-if="cancelling" class="cancellation-note">注销后所有设备立即退出，且不可撤销。满 30 天后，账号及相关数据将被彻底删除。</p>
      <div @submit.prevent="submit">
        <ElForm label-position="top" :disabled="submitting">
          <ElFormItem label="当前密码" for="settings-current-password" :error="errors.currentPassword">
            <PasswordInput
              id="settings-current-password"
              v-model="form.currentPassword"
              label="当前密码"
              autocomplete="current-password"
              :disabled="submitting"
              @input="errors.currentPassword = ''"
            />
          </ElFormItem>
          <template v-if="!cancelling">
            <ElFormItem label="新密码" for="settings-new-password" :error="errors.newPassword">
              <PasswordInput
                id="settings-new-password"
                v-model="form.newPassword"
                label="新密码"
                autocomplete="new-password"
                placeholder="8–20 个字符，含英文字母和数字"
                :disabled="submitting"
                @input="errors.newPassword = ''; errors.newPasswordConfirmation = ''"
              />
            </ElFormItem>
            <ElFormItem
              label="确认新密码"
              for="settings-confirm-password"
              :error="errors.newPasswordConfirmation"
            >
              <PasswordInput
                id="settings-confirm-password"
                v-model="form.newPasswordConfirmation"
                label="确认新密码"
                autocomplete="new-password"
                :disabled="submitting"
                @input="errors.newPasswordConfirmation = ''"
              />
            </ElFormItem>
          </template>
          <ElAlert v-if="submitError" :title="submitError" type="error" :closable="false" show-icon />
          <div class="dialog-actions">
            <ElButton :disabled="submitting" @click="dialogOpen = false">取消</ElButton>
            <ElButton
              :class="{ 'auth-action': !cancelling }"
              :type="cancelling ? 'danger' : 'primary'"
              native-type="submit"
              :loading="submitting"
            >
              {{ cancelling ? '确认注销' : '保存新密码' }}
            </ElButton>
          </div>
        </ElForm>
      </div>
    </ElDialog>
  </div>
</template>

<style scoped>
.account-settings {
  display: grid;
  gap: 16px;
}

.settings-panel {
  padding: 20px;
  border: 1px solid #dce5ef;
  border-radius: 14px;
  background: white;
}

.settings-panel h2 {
  margin: 0 0 12px;
  font-size: 1.125rem;
}

.account-info {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
  margin: 0;
}

.account-info dt,
.settings-panel p {
  color: #526478;
}

.account-info dd {
  margin: 0;
  font-weight: 600;
}

.danger-panel {
  border-color: #ecc9d0;
}

.settings-panel p,
.cancellation-note {
  margin: 0 0 12px;
}

.dialog-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 16px;
}

.dialog-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}
</style>

<script setup lang="ts">
import { ElAlert, ElButton, ElDialog, ElForm, ElFormItem, ElInput, ElMessageBox } from 'element-plus'
import 'element-plus/es/components/input/style/css'
import 'element-plus/es/components/message-box/style/css'
import { ref, watch } from 'vue'
import { getApiError } from '../../api/client'
import { createLedger, renameLedger } from '../../api/ledgers'
import type { Ledger } from '../../api/ledgers'

const open = defineModel<boolean>({ required: true })
const props = defineProps<{ ledger?: Ledger }>()
const emit = defineEmits<{ saved: [ledger: Ledger, renamed: boolean] }>()
const name = ref('')
const originalName = ref('')
const nameError = ref('')
const submitError = ref('')
const submitting = ref(false)
let confirmingDiscard = false
const input = ref<InstanceType<typeof ElInput>>()

function clearErrors() {
  nameError.value = ''
  submitError.value = ''
}

watch(open, (visible) => {
  if (!visible) return
  originalName.value = props.ledger?.name ?? ''
  name.value = originalName.value
  clearErrors()
})

async function requestClose(close: () => void) {
  if (submitting.value || confirmingDiscard) return
  // 编辑时预填原名称，只有实际改动过的名称需要放弃确认。
  if (name.value !== originalName.value) {
    confirmingDiscard = true
    try {
      await ElMessageBox.confirm('当前内容尚未保存，确定放弃吗？', '放弃修改', {
        cancelButtonText: '继续编辑',
        confirmButtonText: '放弃修改',
        confirmButtonClass: 'auth-action',
        closeOnClickModal: false,
        center: true,
      })
    } catch {
      return
    } finally {
      confirmingDiscard = false
    }
  }
  close()
}

async function submit() {
  if (submitting.value) return
  clearErrors()
  if (!name.value) {
    nameError.value = '请输入账本名称'
  } else if ([...name.value].length > 12 || /[^\p{Script=Han}A-Za-z0-9]/u.test(name.value)) {
    nameError.value = '使用 1–12 个中文、英文字母或数字'
  }
  if (nameError.value) {
    input.value?.focus()
    return
  }

  submitting.value = true
  const currentLedger = props.ledger
  try {
    const ledger = currentLedger ? await renameLedger(currentLedger.id, name.value) : await createLedger(name.value)
    open.value = false
    emit('saved', ledger, Boolean(currentLedger))
  } catch (error) {
    const response = getApiError(error)?.data
    const fieldError = response?.errors.find((item) => item.field === 'name')
    if (response?.code === 'LEDGER_NAME_TAKEN' || fieldError) {
      nameError.value = fieldError?.message ?? '账本名称已存在，请更换名称'
    } else {
      submitError.value = response?.message || `${currentLedger ? '保存' : '创建'}账本失败，请检查连接后重试。`
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <ElDialog
    v-model="open"
    :title="ledger ? '编辑账本' : '新建账本'"
    width="min(440px, calc(100vw - 32px))"
    align-center
    :before-close="requestClose"
    :close-on-click-modal="!submitting"
    :close-on-press-escape="!submitting"
    :show-close="!submitting"
    @open-auto-focus="input?.focus()"
  >
    <div @submit.prevent="submit">
      <ElForm label-position="top" :disabled="submitting">
        <ElFormItem label="账本名称" for="new-ledger-name" :error="nameError">
          <ElInput id="new-ledger-name" ref="input" v-model="name" autocomplete="off" @input="clearErrors" />
        </ElFormItem>
        <p class="name-hint">使用 1–12 个中文、英文字母或数字。</p>
        <ElAlert v-if="submitError" :title="submitError" type="error" :closable="false" show-icon />
        <div class="dialog-actions">
          <ElButton @click="requestClose(() => { open = false })">取消</ElButton>
          <ElButton class="auth-action" type="primary" native-type="submit" :loading="submitting">
            {{ ledger ? '保存修改' : '创建账本' }}
          </ElButton>
        </div>
      </ElForm>
    </div>
  </ElDialog>
</template>

<style scoped>
.name-hint {
  color: #526478;
  margin: 0 0 12px;
}

.dialog-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 20px;
}
</style>

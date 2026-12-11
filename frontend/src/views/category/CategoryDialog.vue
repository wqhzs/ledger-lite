<script setup lang="ts">
import { ElAlert, ElButton, ElDialog, ElForm, ElFormItem, ElInput, ElMessageBox, ElOption, ElSelect } from 'element-plus'
import 'element-plus/es/components/input/style/css'
import 'element-plus/es/components/message-box/style/css'
import 'element-plus/es/components/select/style/css'
import { computed, ref, watch } from 'vue'
import { createCategory, updateCategory } from '../../api/categories'
import type { Category, CategoryNode } from '../../api/categories'
import { getApiError } from '../../api/client'
import type { EntryType } from '../../api/entries'

const open = defineModel<boolean>({ required: true })
const props = defineProps<{
  ledgerId: string
  entryType: EntryType
  parents: CategoryNode[]
  mode: 'parent' | 'child' | 'rename'
  target: Category | undefined
}>()
const emit = defineEmits<{ saved: [] }>()
const input = ref<InstanceType<typeof ElInput>>()
const name = ref('')
const parentId = ref('')
const nameError = ref('')
const parentError = ref('')
const submitError = ref('')
const submitting = ref(false)
let confirmingDiscard = false

const title = computed(() => {
  if (props.mode === 'rename') return '编辑分类'
  return props.mode === 'parent' ? '新建一级分类' : '新建二级分类'
})
const originalName = computed(() => props.target?.name ?? '')
const originalParentId = computed(() => props.target?.parentCategoryId ?? '')
const hasParent = computed(() => props.mode === 'child' || Boolean(originalParentId.value))
const changedName = computed(() => name.value !== originalName.value)
const changedParent = computed(() => parentId.value !== originalParentId.value)

watch(open, (visible) => {
  if (!visible) return
  name.value = originalName.value
  parentId.value = originalParentId.value
  clearErrors()
})

function clearErrors() {
  nameError.value = ''
  parentError.value = ''
  submitError.value = ''
}

async function requestClose(close: () => void) {
  if (submitting.value || confirmingDiscard) return
  if (props.target && (changedName.value || changedParent.value)) {
    confirmingDiscard = true
    try {
      await ElMessageBox.confirm('当前内容尚未保存，确定放弃吗？', '放弃修改', {
        cancelButtonText: '继续编辑',
        confirmButtonText: '放弃修改',
        closeOnClickModal: false,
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
  if (submitting.value || confirmingDiscard) return
  clearErrors()
  if (!name.value) {
    nameError.value = '请输入分类名称'
  } else if ([...name.value].length > 12 || /[^\p{Script=Han}A-Za-z0-9]/u.test(name.value)) {
    nameError.value = '使用 1–12 个中文、英文字母或数字'
  }
  if (hasParent.value && !parentId.value) parentError.value = '请选择所属一级分类'
  if (nameError.value) input.value?.focus()
  if (nameError.value || parentError.value) return
  if (props.target && !changedName.value && !changedParent.value) {
    open.value = false
    return
  }

  submitting.value = true
  try {
    if (props.target) {
      // 只发送实际改动，保留用户在其他页面单独更新的字段。
      await updateCategory(props.ledgerId, props.target.id, {
        ...(changedName.value ? { name: name.value } : {}),
        ...(changedParent.value ? { parentCategoryId: parentId.value } : {}),
      })
    } else {
      await createCategory(props.ledgerId, {
        entryType: props.entryType, name: name.value, parentCategoryId: parentId.value || null,
      })
    }
    open.value = false
    emit('saved')
  } catch (cause) {
    const response = getApiError(cause)?.data
    nameError.value = response?.errors.find((item) => item.field === 'name')?.message ?? ''
    parentError.value = response?.errors.find((item) => item.field === 'parentCategoryId')?.message ?? ''
    if (response?.code === 'CATEGORY_NAME_TAKEN') nameError.value = '当前账本已存在同名分类'
    if (!nameError.value && !parentError.value) {
      submitError.value = response?.message || '保存分类失败，请重试。'
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <ElDialog v-model="open" :title="title" align-center width="min(440px, calc(100vw - 32px))"
    :before-close="requestClose" :close-on-click-modal="!submitting" :close-on-press-escape="!submitting"
    :show-close="!submitting" @open-auto-focus="input?.focus()">
    <div @submit.prevent="submit">
      <ElForm label-position="top" :disabled="submitting">
        <ElFormItem label="分类名称" for="category-name" :error="nameError">
          <ElInput id="category-name" ref="input" v-model="name" autocomplete="off" @input="nameError = ''" />
        </ElFormItem>
        <ElFormItem v-if="hasParent" label="所属一级分类" for="category-parent" :error="parentError">
          <ElSelect id="category-parent" v-model="parentId" placeholder="请选择一级分类" @change="parentError = ''">
            <ElOption v-for="parent in parents" :key="parent.id" :label="parent.name" :value="parent.id" />
          </ElSelect>
        </ElFormItem>
        <ElAlert v-if="submitError" :title="submitError" type="error" :closable="false" show-icon />
        <div class="dialog-actions">
          <ElButton @click="requestClose(() => { open = false })">取消</ElButton>
          <ElButton class="auth-action" type="primary" native-type="submit" :loading="submitting">
            {{ mode === 'rename' ? '保存修改' : '创建分类' }}
          </ElButton>
        </div>
      </ElForm>
    </div>
  </ElDialog>
</template>

<style scoped>
.dialog-actions { display: flex; justify-content: flex-end; margin-top: 20px; }
</style>

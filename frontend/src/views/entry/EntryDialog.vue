<script setup lang="ts">
import { ElAlert, ElButton, ElCascader, ElConfigProvider, ElDatePicker, ElDialog, ElForm, ElFormItem, ElInput, ElMessageBox, ElOption, ElSelect } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/es/components/cascader/style/css'
import 'element-plus/es/components/date-picker/style/css'
import 'element-plus/es/components/form/style/css'
import 'element-plus/es/components/form-item/style/css'
import 'element-plus/es/components/input/style/css'
import 'element-plus/es/components/message-box/style/css'
import 'element-plus/es/components/select/style/css'
import { computed, reactive, ref, watch } from 'vue'
import { getApiError } from '../../api/client'
import { createEntry, updateEntry } from '../../api/entries'
import type { CategoryNode } from '../../api/categories'
import type { Entry, EntryForm, EntryType } from '../../api/entries'
import { categoryOptions } from './categoryOptions'

const open = defineModel<boolean>({ required: true })
const props = defineProps<{ ledgerId: string; entry?: Entry; categories: CategoryNode[] }>()
const emit = defineEmits<{ saved: [] }>()
const form = reactive({ entryType: 0 as EntryType, categoryId: '', amount: '', occurredAt: '', remark: '' })
const submitting = ref(false)
const fieldErrors = ref<Partial<Record<keyof typeof form, string>>>({})
const submitError = ref('')
const options = computed(() => categoryOptions(props.categories.filter((category) => category.entryType === form.entryType), false))
const segmenter = new Intl.Segmenter('zh', { granularity: 'grapheme' })
let initial = ''
let confirmingDiscard = false

function nowInBeijing() {
  return new Date(Date.now() + 8 * 60 * 60 * 1000).toISOString().slice(0, 19)
}

function disabledEntryDate(date: Date) {
  const year = String(date.getFullYear()).padStart(4, '0')
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return date.getFullYear() < 1 || `${year}-${month}-${day}` > nowInBeijing().slice(0, 10)
}

watch(open, (visible) => {
  if (!visible) return
  const entry = props.entry
  form.entryType = entry?.entryType ?? 0
  form.categoryId = entry?.categoryId ?? ''
  form.amount = entry?.amount ?? ''
  form.occurredAt = entry?.occurredAt.slice(0, 19) ?? nowInBeijing()
  form.remark = entry?.remark ?? ''
  initial = JSON.stringify(form)
  fieldErrors.value = {}
  submitError.value = ''
})

async function requestClose(close: () => void) {
  if (submitting.value || confirmingDiscard) return
  if (JSON.stringify(form) !== initial) {
    confirmingDiscard = true
    try {
      await ElMessageBox.confirm('当前内容尚未保存，确定放弃吗？', '放弃修改', {
        cancelButtonText: '继续编辑', confirmButtonText: '放弃修改', confirmButtonClass: 'auth-action',
        center: true, closeOnClickModal: false,
      })
    } catch {
      return
    } finally {
      confirmingDiscard = false
    }
  }
  close()
}

function validate(): EntryForm | undefined {
  const amount = form.amount
  // 金额一直保留为字符串，避免 JavaScript 浮点数丢失分精度。
  if (!/^\d{1,17}(\.\d{1,2})?$/.test(amount) || !/[1-9]/.test(amount)) {
    fieldErrors.value.amount = '请输入大于 0 的金额，最多 17 位整数和 2 位小数。'
  }
  if (!form.categoryId) {
    fieldErrors.value.categoryId = '请选择对应收支类型的二级分类。'
  }
  const time = form.occurredAt.length === 16 ? `${form.occurredAt}:00` : form.occurredAt
  if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}$/.test(time) || time.startsWith('0000') || time > nowInBeijing()) {
    fieldErrors.value.occurredAt = '请输入有效的北京时间，且不能晚于当前时间。'
  }
  const remark = form.remark.replace(/^[\p{Zs}\t]+|[\p{Zs}\t]+$/gu, '')
  if ([...segmenter.segment(remark)].length > 100) {
    fieldErrors.value.remark = '备注最多 100 个字符。'
  }
  if (Object.keys(fieldErrors.value).length) return
  return { amount, categoryId: form.categoryId, occurredAt: `${time}+08:00`, remark: remark || null }
}

function restrictAmountInput(event: InputEvent) {
  // 拦截非法字符而不是删掉它们，避免粘贴负数时误记为正金额。
  if (event.data && /[^0-9.]/.test(event.data)) event.preventDefault()
}

async function submit() {
  if (submitting.value) return
  fieldErrors.value = {}
  submitError.value = ''
  const payload = validate()
  if (!payload) return
  submitting.value = true
  try {
    if (props.entry) await updateEntry(props.ledgerId, props.entry.id, payload)
    else await createEntry(props.ledgerId, { ...payload, entryType: form.entryType })
    open.value = false
    emit('saved')
  } catch (cause) {
    const response = getApiError(cause)?.data
    for (const { field, message } of response?.errors ?? []) {
      if (Object.hasOwn(form, field)) fieldErrors.value[field as keyof typeof form] = message
      else submitError.value ||= message
    }
    if (!Object.keys(fieldErrors.value).length) {
      submitError.value ||= response?.message || '保存流水失败，请重试。'
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <ElDialog v-model="open" :title="entry ? '编辑流水' : '记一笔'" align-center
    width="min(440px, calc(100vw - 32px))" :before-close="requestClose" :show-close="!submitting"
    :close-on-click-modal="!submitting" :close-on-press-escape="!submitting">
    <div @submit.prevent="submit">
      <ElForm label-position="top" :disabled="submitting" v-bind="{ novalidate: true }">
        <ElFormItem label="收支类型" for="entry-type" :error="fieldErrors.entryType">
          <ElSelect id="entry-type" v-model="form.entryType" :disabled="!!entry"
            @change="form.categoryId = ''; fieldErrors.entryType = ''; fieldErrors.categoryId = ''">
            <ElOption label="支出" :value="0" />
            <ElOption label="收入" :value="1" />
          </ElSelect>
        </ElFormItem>
        <ElFormItem label="金额（元）" for="entry-amount" :error="fieldErrors.amount">
          <ElInput id="entry-amount" v-model="form.amount" inputmode="decimal" placeholder="0.00"
            v-bind="{ onBeforeinput: restrictAmountInput }" @input="fieldErrors.amount = ''" />
        </ElFormItem>
        <ElFormItem class="category-field" label="分类" :error="fieldErrors.categoryId">
          <ElCascader :model-value="form.categoryId" :options="options" :props="{ emitPath: false }"
            @update:model-value="form.categoryId = typeof $event === 'string' ? $event : ''; fieldErrors.categoryId = ''"
            placeholder="请选择" />
        </ElFormItem>
        <ElFormItem class="occurred-at-field" label="发生时间（北京时间）" for="entry-occurred-at" :error="fieldErrors.occurredAt">
          <ElConfigProvider :locale="zhCn">
            <ElDatePicker id="entry-occurred-at" :model-value="form.occurredAt" type="datetime"
              format="YYYY-MM-DD HH:mm:ss" value-format="YYYY-MM-DD[T]HH:mm:ss" :disabled-date="disabledEntryDate"
              :show-now="false" placeholder="请选择发生时间"
              @update:model-value="form.occurredAt = typeof $event === 'string' ? $event : ''; fieldErrors.occurredAt = ''" />
          </ElConfigProvider>
        </ElFormItem>
        <ElFormItem label="备注（最多 100 字）" for="entry-remark" :error="fieldErrors.remark">
          <ElInput id="entry-remark" v-model="form.remark" type="textarea" :rows="3" @input="fieldErrors.remark = ''" />
        </ElFormItem>
        <ElAlert v-if="submitError" :title="submitError" type="error" :closable="false" show-icon />
        <div class="entry-actions">
          <ElButton :disabled="submitting" @click="requestClose(() => { open = false })">取消</ElButton>
          <ElButton class="auth-action" type="primary" native-type="submit" :loading="submitting">保存</ElButton>
        </div>
      </ElForm>
    </div>
  </ElDialog>
</template>

<style scoped>
.category-field :deep(.el-cascader) { width: 100%; }
.occurred-at-field :deep(.el-date-editor) { --el-date-editor-width: 100%; }
.entry-actions { display: flex; justify-content: flex-end; margin-top: 20px; }
</style>

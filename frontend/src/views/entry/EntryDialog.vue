<script setup lang="ts">
import { ElAlert, ElButton, ElCascader, ElDialog, ElMessageBox } from 'element-plus'
import 'element-plus/es/components/cascader/style/css'
import 'element-plus/es/components/message-box/style/css'
import { computed, reactive, ref, watch } from 'vue'
import { getApiError } from '../../api/client'
import { createEntry, updateEntry } from '../../api/entries'
import type { CategoryNode, Entry, EntryForm, EntryType } from '../../api/entries'
import { categoryOptions } from './categoryOptions'

const open = defineModel<boolean>({ required: true })
const props = defineProps<{ ledgerId: string; entry?: Entry; categories: CategoryNode[] }>()
const emit = defineEmits<{ saved: [] }>()
const form = reactive({ entryType: 0 as EntryType, categoryId: '', amount: '', occurredAt: '', remark: '' })
const submitting = ref(false)
const error = ref('')
const options = computed(() => categoryOptions(props.categories.filter((category) => category.entryType === form.entryType), false))
const segmenter = new Intl.Segmenter('zh', { granularity: 'grapheme' })
let initial = ''
let confirmingDiscard = false

function nowInBeijing() {
  return new Date(Date.now() + 8 * 60 * 60 * 1000).toISOString().slice(0, 19)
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
  error.value = ''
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
    error.value = '请输入大于 0 的金额，最多 17 位整数和 2 位小数。'
    return
  }
  if (!form.categoryId) {
    error.value = '请选择对应收支类型的二级分类。'
    return
  }
  const time = form.occurredAt.length === 16 ? `${form.occurredAt}:00` : form.occurredAt
  if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}$/.test(time) || time.startsWith('0000') || time > nowInBeijing()) {
    error.value = '请输入有效的北京时间，且不能晚于当前时间。'
    return
  }
  const remark = form.remark.replace(/^[\p{Zs}\t]+|[\p{Zs}\t]+$/gu, '')
  if ([...segmenter.segment(remark)].length > 100) {
    error.value = '备注最多 100 个字符。'
    return
  }
  return { amount, categoryId: form.categoryId, occurredAt: `${time}+08:00`, remark: remark || null }
}

function restrictAmountInput(event: InputEvent) {
  // 拦截非法字符而不是删掉它们，避免粘贴负数时误记为正金额。
  if (event.data && /[^0-9.]/.test(event.data)) event.preventDefault()
}

async function submit() {
  if (submitting.value) return
  error.value = ''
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
    error.value = response?.errors[0]?.message || response?.message || '保存流水失败，请重试。'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <ElDialog v-model="open" :title="entry ? '编辑流水' : '记一笔'" align-center
    width="min(480px, calc(100vw - 32px))" :before-close="requestClose" :show-close="!submitting"
    :close-on-click-modal="!submitting" :close-on-press-escape="!submitting">
    <form class="entry-form" @submit.prevent="submit">
      <label>收支类型
        <select v-model.number="form.entryType" class="native-control" :disabled="!!entry || submitting" @change="form.categoryId = ''">
          <option :value="0">支出</option><option :value="1">收入</option>
        </select>
      </label>
      <label>金额（元）
        <input v-model="form.amount" class="native-control" inputmode="decimal" placeholder="0.00" :disabled="submitting"
          @beforeinput="restrictAmountInput">
      </label>
      <label>分类
        <ElCascader :model-value="form.categoryId" :options="options" :props="{ emitPath: false }"
          @update:model-value="form.categoryId = typeof $event === 'string' ? $event : ''"
          :disabled="submitting" placeholder="请选择" />
      </label>
      <label>发生时间（北京时间）
        <input v-model="form.occurredAt" class="native-control" type="datetime-local" step="1" min="0001-01-01T00:00:00"
          :max="nowInBeijing()" :disabled="submitting">
      </label>
      <label>备注（最多 100 字）
        <textarea v-model="form.remark" class="native-control" rows="3" :disabled="submitting" />
      </label>
      <ElAlert v-if="error" :title="error" type="error" :closable="false" show-icon />
      <div class="entry-actions">
        <ElButton :disabled="submitting" @click="requestClose(() => { open = false })">取消</ElButton>
        <ElButton class="auth-action" type="primary" native-type="submit" :loading="submitting">保存</ElButton>
      </div>
    </form>
  </ElDialog>
</template>

<style scoped>
.entry-form, .entry-form label { display: grid; gap: 6px; }
.entry-form { gap: 14px; }
/* 原生表单控件独立设样式，分类选择器的边框由 Element Plus 绘制。 */
.native-control {
  box-sizing: border-box; width: 100%; min-height: 34px; padding: 6px 9px; font: inherit;
  color: inherit; border: 1px solid #dcdfe6; border-radius: 4px; background: white;
}
.native-control:focus-visible { outline: 2px solid #43a696; outline-offset: 1px; }
.entry-actions { display: flex; justify-content: flex-end; }
</style>

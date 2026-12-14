<script setup lang="ts">
import { ElAlert, ElButton, ElCascader, ElConfigProvider, ElDatePicker, ElDialog, ElInput, ElMessage, ElOption, ElSelect } from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/es/components/date-picker/style/css'
import 'element-plus/es/components/input/style/css'
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/select/style/css'
import { computed, onMounted, reactive, ref } from 'vue'
import { getApiError } from '../../api/client'
import { getCategoryTree } from '../../api/categories'
import type { CategoryNode } from '../../api/categories'
import { deleteEntries, deleteEntry, exportEntries, getEntries, selectEntries } from '../../api/entries'
import type { Entry, EntryFilters, EntryPage } from '../../api/entries'
import { categoryOptions } from './categoryOptions'
import EntryDialog from './EntryDialog.vue'

const props = defineProps<{ ledgerId: string }>()
const draft = reactive({ keyword: '', startDate: '', endDate: '', entryType: '' as '' | '0' | '1', categoryId: '' })
const applied = ref<EntryFilters>({})
const data = ref<EntryPage>()
const categories = ref<CategoryNode[]>([])
const loading = ref(false)
const loadingCategories = ref(true)
const selecting = ref(false)
const exporting = ref(false)
const loadError = ref('')
const categoryError = ref('')
const filterError = ref('')
const selectionError = ref('')
const selected = ref(new Set<string>())
const editorOpen = ref(false)
const editing = ref<Entry>()
const deletionOpen = ref(false)
const deletion = ref<{ ids: string[]; bulk: boolean }>()
const deleting = ref(false)
const deleteError = ref('')
let requestedPage = 1

const items = computed(() => data.value?.items ?? [])
const page = computed(() => data.value?.page ?? 1)
const summary = computed(() => data.value?.summary ?? { balance: '0.00', income: '0.00', expense: '0.00' })
const busy = computed(() => loading.value || selecting.value || deleting.value)
const categoryFilterOptions = computed(() => categoryOptions(categories.value.filter((category) =>
  draft.entryType === '' || String(category.entryType) === draft.entryType), true))
const currentPageSelected = computed(() => items.value.length > 0 && items.value.every((item) => selected.value.has(item.id)))
const currentPagePartlySelected = computed(() => !currentPageSelected.value && items.value.some((item) => selected.value.has(item.id)))

function explain(cause: unknown, fallback: string) {
  const response = getApiError(cause)?.data
  return response?.errors?.[0]?.message || response?.message || fallback
}

async function loadEntries(targetPage = page.value) {
  requestedPage = targetPage
  loading.value = true
  loadError.value = ''
  try {
    data.value = await getEntries(props.ledgerId, applied.value, targetPage)
  } catch (cause) {
    loadError.value = explain(cause, '流水加载失败，请重试。')
  } finally {
    loading.value = false
  }
}

async function loadCategories() {
  loadingCategories.value = true
  categoryError.value = ''
  try {
    const [expense, income] = await Promise.all([getCategoryTree(props.ledgerId, 0), getCategoryTree(props.ledgerId, 1)])
    categories.value = [...expense, ...income]
  } catch (cause) {
    categoryError.value = explain(cause, '分类加载失败，请重试。')
  } finally {
    loadingCategories.value = false
  }
}

function query() {
  if (busy.value) return
  filterError.value = ''
  if (Boolean(draft.startDate) !== Boolean(draft.endDate) || draft.startDate > draft.endDate) {
    filterError.value = '请选择完整的日期区间，结束日期不得早于开始日期。'
    return
  }
  applied.value = {
    keyword: draft.keyword || undefined,
    startDate: draft.startDate || undefined,
    endDate: draft.endDate || undefined,
    entryType: draft.entryType === '' ? undefined : draft.entryType === '0' ? 0 : 1,
    categoryId: draft.categoryId || undefined,
  }
  clearSelection()
  void loadEntries(1)
}

function reset() {
  Object.assign(draft, { keyword: '', startDate: '', endDate: '', entryType: '', categoryId: '' })
  query()
}

function toggle(id: string, checked: boolean) {
  if (checked) selected.value.add(id)
  else selected.value.delete(id)
}

function togglePage(checked: boolean) {
  for (const item of items.value) toggle(item.id, checked)
}

function clearSelection() {
  selected.value.clear()
  selectionError.value = ''
}

async function selectAll() {
  if (busy.value) return
  selecting.value = true
  selectionError.value = ''
  try {
    // 全选保存服务器返回的 ID 快照，用户可以跨页取消单条勾选。
    selected.value = new Set(await selectEntries(props.ledgerId, applied.value))
  } catch (cause) {
    selectionError.value = explain(cause, '无法选中全部流水，请重试。')
  } finally {
    selecting.value = false
  }
}

async function downloadExcel() {
  if (exporting.value || busy.value || !data.value?.total || loadError.value) return
  exporting.value = true
  try {
    const { file, filename, containsTextAmounts } = await exportEntries(props.ledgerId, applied.value)
    const url = URL.createObjectURL(file)
    const link = document.createElement('a')
    link.href = url
    link.download = filename
    link.click()
    setTimeout(() => URL.revokeObjectURL(url), 1000)
    if (containsTextAmounts) {
      ElMessage.warning('Excel 的 SUM 会跳过文本金额单元格，完整合计可在流水页查看。')
    } else {
      ElMessage.success('流水已导出')
    }
  } catch (cause) {
    ElMessage.error(explain(cause, '流水导出失败，请重试。'))
  } finally {
    exporting.value = false
  }
}

function openEditor(entry?: Entry) {
  editing.value = entry
  editorOpen.value = true
}

function openDelete(ids: string[], bulk: boolean) {
  if (ids.length === 0 || busy.value) return
  deletion.value = { ids, bulk }
  deleteError.value = ''
  deletionOpen.value = true
}

async function confirmDelete() {
  const batch = deletion.value
  if (!batch || deleting.value) return
  deleting.value = true
  deleteError.value = ''
  try {
    if (batch.bulk) await deleteEntries(props.ledgerId, batch.ids)
    else await deleteEntry(props.ledgerId, batch.ids[0])
    for (const id of batch.ids) selected.value.delete(id)
    deletionOpen.value = false
    ElMessage.success('流水已删除')
    await loadEntries()
  } catch (cause) {
    deleteError.value = getApiError(cause)?.status === 413
      ? '选中的流水过多，请缩小筛选范围后重新全选。'
      : explain(cause, '删除失败，请重试。')
  } finally {
    deleting.value = false
  }
}

function onSaved() {
  ElMessage.success('流水已保存')
  void loadEntries()
}

function money(value: string) {
  return value.replace(/\B(?=(\d{3})+\.)/g, ',')
}

onMounted(() => {
  void loadEntries(1)
  void loadCategories()
})
</script>

<template>
  <div class="entry-page">
    <div class="entry-toolbar">
      <dl class="summary" aria-label="筛选结果汇总，金额单位人民币">
        <div><dt>结余</dt><dd>{{ money(summary.balance) }}</dd></div>
        <div><dt>收入</dt><dd class="income">{{ money(summary.income) }}</dd></div>
        <div><dt>支出</dt><dd class="expense">{{ money(summary.expense) }}</dd></div>
      </dl>
      <div class="button-row">
        <ElButton :loading="exporting" :disabled="busy || !data?.total || !!loadError" @click="downloadExcel">导出 Excel</ElButton>
        <ElButton class="auth-action" type="primary" :disabled="busy || loadingCategories || !!categoryError || !!loadError"
          @click="openEditor()">＋ 记一笔</ElButton>
      </div>
    </div>

    <div v-if="categoryError" class="error-row">
      <ElAlert :title="categoryError" type="error" :closable="false" />
      <ElButton @click="loadCategories">重试加载分类</ElButton>
    </div>
    <form class="panel filters" @submit.prevent="query">
      <label class="keyword-filter">备注搜索
        <ElInput v-model="draft.keyword" placeholder="输入备注关键词" :disabled="busy" />
      </label>
      <ElConfigProvider :locale="zhCn">
        <label class="filter-field">开始日期
          <ElDatePicker :model-value="draft.startDate" type="date" placeholder="开始日期"
            format="YYYY-MM-DD" value-format="YYYY-MM-DD" :disabled="busy"
            @update:model-value="draft.startDate = typeof $event === 'string' ? $event : ''" />
        </label>
        <label class="filter-field">结束日期
          <ElDatePicker :model-value="draft.endDate" type="date" placeholder="结束日期"
            format="YYYY-MM-DD" value-format="YYYY-MM-DD" :disabled="busy"
            @update:model-value="draft.endDate = typeof $event === 'string' ? $event : ''" />
        </label>
      </ElConfigProvider>
      <label class="filter-field">收支类型
        <ElSelect v-model="draft.entryType" placeholder="全部类型" :disabled="busy" @change="draft.categoryId = ''">
          <ElOption label="全部类型" value="" />
          <ElOption label="支出" value="0" />
          <ElOption label="收入" value="1" />
        </ElSelect>
      </label>
      <label class="filter-field">分类
        <ElCascader :model-value="draft.categoryId" :options="categoryFilterOptions"
          @update:model-value="draft.categoryId = typeof $event === 'string' ? $event : ''"
          :props="{ checkStrictly: true, emitPath: false }" clearable placeholder="全部分类"
          :disabled="busy || loadingCategories || !!categoryError" />
      </label>
      <div class="filter-buttons">
        <ElButton class="auth-action" type="primary" native-type="submit" :disabled="busy">查询</ElButton>
        <ElButton :disabled="busy" @click="reset">重置</ElButton>
      </div>
      <ElAlert v-if="filterError" class="filter-error" :title="filterError" type="error" :closable="false" />
    </form>

    <section class="panel" aria-label="流水列表" :aria-busy="loading">
      <div class="list-heading">
        <span>{{ data?.total ?? 0 }} 条流水<span v-if="selected.size"> · 已选 {{ selected.size }} 条</span></span>
        <div class="button-row">
          <ElButton :loading="selecting" :disabled="busy || !data?.total || !!loadError" @click="selectAll">选中全部筛选结果</ElButton>
          <ElButton v-if="selected.size" :disabled="busy" @click="clearSelection">取消选择</ElButton>
          <ElButton type="danger" plain :disabled="busy || !selected.size" @click="openDelete([...selected], true)">批量删除</ElButton>
        </div>
      </div>
      <ElAlert v-if="selectionError" :title="selectionError" type="error" :closable="false" />
      <div v-if="loadError" class="error-row">
        <ElAlert :title="loadError" type="error" :closable="false" />
        <ElButton :disabled="busy" @click="loadEntries(requestedPage)">重试</ElButton>
      </div>
      <p v-else-if="loading" role="status" class="empty-state">正在加载流水…</p>
      <p v-else-if="!items.length" role="status" class="empty-state">没有符合条件的流水。当前无可导出的流水。</p>
      <div v-else class="entry-table">
        <table>
          <thead><tr>
            <th scope="col"><input type="checkbox" aria-label="选择当前页" :checked="currentPageSelected"
              :indeterminate="currentPagePartlySelected" :disabled="busy"
              @change="togglePage(($event.target as HTMLInputElement).checked)"></th>
            <th scope="col" class="amount">金额（CNY）</th>
            <th scope="col">发生时间</th><th scope="col">类型</th><th scope="col">分类</th>
            <th scope="col">备注</th><th scope="col">操作</th>
          </tr></thead>
          <tbody>
            <template v-for="(entry, index) in items" :key="entry.id">
              <tr v-if="index === 0 || entry.occurredAt.slice(0, 10) !== items[index - 1]?.occurredAt.slice(0, 10)" class="date-group">
                <th colspan="7">{{ entry.occurredAt.slice(0, 10) }}</th>
              </tr>
              <tr>
                <td><input type="checkbox" aria-label="选择流水" :checked="selected.has(entry.id)" :disabled="busy"
                  @change="toggle(entry.id, ($event.target as HTMLInputElement).checked)"></td>
                <td class="amount" :class="entry.entryType === 1 ? 'income' : 'expense'">
                  {{ entry.entryType === 1 ? '+' : '−' }}{{ money(entry.amount) }}
                </td>
                <td class="timestamp">{{ entry.occurredAt.slice(0, 19).replace('T', ' ') }}</td>
                <td>{{ entry.entryType === 1 ? '收入' : '支出' }}</td>
                <td><span class="truncate" :title="entry.categoryName">{{ entry.categoryName }}</span></td>
                <td><span class="truncate remark" :title="entry.remark ?? undefined">{{ entry.remark || '—' }}</span></td>
                <td class="row-actions">
                  <ElButton link :disabled="busy || loadingCategories || !!categoryError" @click="openEditor(entry)">编辑</ElButton>
                  <ElButton link type="danger" :disabled="busy" @click="openDelete([entry.id], false)">删除</ElButton>
                </td>
              </tr>
            </template>
          </tbody>
        </table>
      </div>
      <div class="pagination">
        <small>第 {{ page }} / {{ Math.max(1, data?.totalPages ?? 0) }} 页 · 每页 {{ data?.pageSize ?? 20 }} 条</small>
        <div class="button-row">
          <ElButton :disabled="busy || page <= 1 || !!loadError" @click="loadEntries(page - 1)">上一页</ElButton>
          <ElButton :disabled="busy || page >= (data?.totalPages ?? 0) || !!loadError" @click="loadEntries(page + 1)">下一页</ElButton>
        </div>
      </div>
    </section>

    <EntryDialog v-model="editorOpen" :entry="editing" :ledger-id="ledgerId" :categories="categories" @saved="onSaved" />
    <ElDialog v-model="deletionOpen" :title="deletion?.bulk ? '批量删除' : '删除流水'" align-center
      width="min(420px, calc(100vw - 32px))" :show-close="!deleting"
      :close-on-click-modal="!deleting" :close-on-press-escape="!deleting">
      <p>{{ deletion?.bulk ? `确定删除选中的 ${deletion.ids.length} 条流水吗？` : '确定要删除该流水吗？' }}</p>
      <ElAlert v-if="deleteError" :title="deleteError" type="error" :closable="false" />
      <template #footer>
        <ElButton :disabled="deleting" @click="deletionOpen = false">取消</ElButton>
        <ElButton type="danger" :loading="deleting" @click="confirmDelete">确认删除</ElButton>
      </template>
    </ElDialog>
  </div>
</template>

<style scoped>
.entry-page { display: grid; gap: 16px; }
.entry-toolbar, .list-heading, .pagination, .error-row {
  display: flex; flex-wrap: wrap; gap: 12px; justify-content: space-between; align-items: center;
}
.summary { display: flex; flex-wrap: wrap; gap: 12px 28px; margin: 0; }
.summary > div { display: flex; align-items: baseline; gap: 8px; white-space: nowrap; }
.summary dt, .pagination small, .empty-state { color: #526478; }
.summary dd { margin: 0; font-size: 1.25rem; font-weight: 650; font-variant-numeric: tabular-nums; }
.income { color: #12685d; }
.expense { color: #b53942; }
.panel { background: white; border: 1px solid #dce5ef; border-radius: 14px; padding: 16px; min-width: 0; }
.filters { display: flex; flex-wrap: wrap; gap: 12px; align-items: end; }
.filters label { display: grid; gap: 4px; }
/* 输入框和下拉框的选中项都继承页面字体，避免浏览器默认控件字体造成差异。 */
.filters :deep(.el-input__inner), .filters :deep(.el-select__selected-item) {
  font-family: inherit;
  font-size: var(--el-font-size-base);
}
.keyword-filter { width: 200px; max-width: 100%; }
.filter-field { width: 180px; max-width: 100%; }
.filter-field :deep(.el-date-editor) { --el-date-editor-width: 100%; min-width: 0; }
.filter-error { flex-basis: 100%; }
.button-row { display: flex; flex-wrap: wrap; gap: 6px; }
.button-row :deep(.el-button + .el-button) { margin-left: 0; }
.entry-table { margin-top: 12px; overflow: auto; }
table { width: 100%; border-collapse: collapse; font-size: 0.875rem; }
th, td { padding: 8px; text-align: left; border-bottom: 1px solid #e8edf3; }
.date-group { background: #f3f6fa; color: #526478; }
.timestamp, .row-actions, .amount { white-space: nowrap; }
.amount { font-variant-numeric: tabular-nums; }
.truncate { max-width: 10rem; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; display: block; }
.remark { max-width: 15rem; }
.pagination { margin-top: 12px; }
.empty-state { text-align: center; padding: 20px 0; }
.error-row :deep(.el-alert) { flex: 1 1 12rem; }
</style>

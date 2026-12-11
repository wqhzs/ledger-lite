<script setup lang="ts">
import { ElAlert, ElButton, ElDialog, ElInput, ElMessage } from 'element-plus'
import 'element-plus/es/components/input/style/css'
import 'element-plus/es/components/message/style/css'
import { computed, ref, watch } from 'vue'
import { deleteCategory, getCategoryTree } from '../../api/categories'
import type { Category, CategoryNode } from '../../api/categories'
import { getApiError } from '../../api/client'
import type { EntryType } from '../../api/entries'
import CategoryDialog from './CategoryDialog.vue'

const props = defineProps<{ ledgerId: string }>()
const entryType = ref<EntryType>(0)
const tree = ref<CategoryNode[]>([])
const searchDraft = ref('')
const query = ref('')
const collapsed = ref(new Set<string>())
const loading = ref(true)
const loadError = ref('')
const refresh = ref(0)
const editorOpen = ref(false)
const editorMode = ref<'parent' | 'child' | 'rename'>('parent')
const editing = ref<Category>()
const deletionOpen = ref(false)
const deletionTarget = ref<Category>()
const deleting = ref(false)
const deleteError = ref('')

const busy = computed(() => loading.value || editorOpen.value || deletionOpen.value)
const visibleGroups = computed(() => {
  return tree.value.flatMap((parent) => {
    if (matches(parent, query.value)) return [{ parent, children: parent.children }]
    const children = parent.children.filter((child) => matches(child, query.value))
    return children.length ? [{ parent, children }] : []
  })
})

watch([entryType, refresh], async ([type], previous, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  if (type !== previous?.[0]) tree.value = []
  loading.value = true
  loadError.value = ''
  try {
    const items = await getCategoryTree(props.ledgerId, type, controller.signal)
    if (!controller.signal.aborted) tree.value = items
  } catch (cause) {
    if (!controller.signal.aborted) {
      loadError.value = getApiError(cause)?.data.message || '分类加载失败，请重试。'
    }
  } finally {
    if (!controller.signal.aborted) loading.value = false
  }
}, { immediate: true })

function matches(category: Category, keyword: string) {
  return category.name.toLowerCase().includes(keyword)
}

function changeType(type: EntryType) {
  if (entryType.value === type) return
  clearSearch()
  entryType.value = type
}

function search() {
  query.value = searchDraft.value.trim().toLowerCase()
  // 仅在提交搜索时展开匹配分组，之后仍可手动折叠。
  if (query.value) {
    for (const { parent } of visibleGroups.value) collapsed.value.delete(parent.id)
  }
}

function clearSearch() {
  searchDraft.value = ''
  query.value = ''
}

function toggle(parentId: string) {
  if (!collapsed.value.delete(parentId)) collapsed.value.add(parentId)
}

function openEditor(mode: typeof editorMode.value, category?: Category) {
  editorMode.value = mode
  editing.value = category
  editorOpen.value = true
}

function handleSaved() {
  ElMessage.success('分类已保存')
  refresh.value++
}

function openDeletion(category: Category) {
  deletionTarget.value = category
  deleteError.value = ''
  deletionOpen.value = true
}

async function confirmDeletion() {
  if (!deletionTarget.value || deleting.value) return
  deleting.value = true
  deleteError.value = ''
  try {
    await deleteCategory(props.ledgerId, deletionTarget.value.id)
    deletionOpen.value = false
    ElMessage.success('分类已删除')
    refresh.value++
  } catch (cause) {
    const response = getApiError(cause)?.data
    deleteError.value = response?.code === 'CATEGORY_IN_USE'
      ? '该分类仍被正常流水使用，无法删除，请先修改相关流水的分类。'
      : response?.message || '删除分类失败，请重试。'
  } finally {
    deleting.value = false
  }
}
</script>

<template>
  <div class="category-page">
    <div class="toolbar">
      <div class="button-row" role="group" aria-label="收支类型">
        <ElButton :type="entryType === 0 ? 'primary' : 'default'" :class="{ 'auth-action': entryType === 0 }"
          v-bind="{ 'aria-pressed': entryType === 0 }"
          :disabled="editorOpen || deletionOpen" @click="changeType(0)">支出分类</ElButton>
        <ElButton :type="entryType === 1 ? 'primary' : 'default'" :class="{ 'auth-action': entryType === 1 }"
          v-bind="{ 'aria-pressed': entryType === 1 }"
          :disabled="editorOpen || deletionOpen" @click="changeType(1)">收入分类</ElButton>
      </div>
      <div class="button-row">
        <ElButton :disabled="busy || !!loadError" @click="openEditor('parent')">新建一级分类</ElButton>
        <ElButton class="auth-action" type="primary" :disabled="busy || !!loadError || !tree.length"
          @click="openEditor('child')">新建二级分类</ElButton>
      </div>
    </div>

    <section class="panel" :aria-busy="loading">
      <form class="search" @submit.prevent="search">
        <label class="search-field" for="category-search">
          搜索当前分类
          <ElInput id="category-search" v-model="searchDraft" placeholder="输入分类名称" :disabled="loading" />
        </label>
        <div class="button-row">
          <ElButton class="auth-action" type="primary" native-type="submit" :disabled="loading || !!loadError">搜索</ElButton>
          <ElButton :disabled="loading" @click="clearSearch">重置</ElButton>
        </div>
      </form>
      <p v-if="loading" class="status" role="status">正在加载分类…</p>
      <div v-else-if="loadError" class="toolbar error-row">
        <ElAlert :title="loadError" type="error" :closable="false" show-icon />
        <ElButton @click="refresh++">重试</ElButton>
      </div>
      <div v-else class="table-wrap">
        <table>
          <thead>
            <tr><th scope="col">分类名称</th><th scope="col">{{ entryType === 0 ? '支出' : '收入' }}</th><th scope="col">操作</th></tr>
          </thead>
          <tbody>
            <tr v-if="!visibleGroups.length">
              <td class="status" colspan="3">{{ query ? '未找到分类' : '暂无分类' }}</td>
            </tr>
            <template v-for="{ parent, children } in visibleGroups" :key="parent.id">
              <tr class="category-parent">
                <th scope="row">
                  <ElButton v-if="children.length" link class="fold" v-bind="{ 'aria-expanded': !collapsed.has(parent.id) }"
                    @click="toggle(parent.id)">
                    <span aria-hidden="true">{{ collapsed.has(parent.id) ? '▸' : '▾' }}</span>
                    {{ parent.name }}
                  </ElButton>
                  <span v-else class="parent-name">{{ parent.name }}</span>
                </th>
                <td class="amount">{{ parent.amount }}</td>
                <td class="actions">
                  <ElButton link v-bind="{ 'aria-label': `编辑分类 ${parent.name}` }" @click="openEditor('rename', parent)">编辑</ElButton>
                  <ElButton link type="danger" v-bind="{ 'aria-label': `删除分类 ${parent.name}` }" @click="openDeletion(parent)">删除</ElButton>
                </td>
              </tr>
              <template v-if="!collapsed.has(parent.id)">
                <tr v-for="child in children" :key="child.id">
                  <th scope="row" class="child">{{ query ? `${parent.name} → ${child.name}` : child.name }}</th>
                  <td class="amount">{{ child.amount }}</td>
                  <td class="actions">
                    <ElButton link v-bind="{ 'aria-label': `编辑分类 ${child.name}` }" @click="openEditor('rename', child)">编辑</ElButton>
                    <ElButton link type="danger" v-bind="{ 'aria-label': `删除分类 ${child.name}` }" @click="openDeletion(child)">删除</ElButton>
                  </td>
                </tr>
              </template>
            </template>
          </tbody>
        </table>
      </div>
    </section>

    <CategoryDialog v-model="editorOpen" :mode="editorMode" :target="editing" :ledger-id="ledgerId"
      :entry-type="entryType" :parents="tree" @saved="handleSaved" />

    <ElDialog v-model="deletionOpen" title="删除分类" align-center width="min(440px, calc(100vw - 32px))"
      :close-on-click-modal="!deleting" :close-on-press-escape="!deleting" :show-close="!deleting">
      <p>确定要删除该分类吗？</p>
      <ElAlert v-if="deleteError" :title="deleteError" type="error" :closable="false" show-icon />
      <template #footer>
        <ElButton :disabled="deleting" @click="deletionOpen = false">取消</ElButton>
        <ElButton type="danger" :loading="deleting" @click="confirmDeletion">删除</ElButton>
      </template>
    </ElDialog>
  </div>
</template>

<style scoped>
.category-page { display: grid; gap: 16px; }
.toolbar, .search, .button-row { display: flex; flex-wrap: wrap; gap: 12px; }
.toolbar { align-items: center; justify-content: space-between; }
.button-row { gap: 8px; }
.button-row :deep(.el-button + .el-button) { margin-left: 0; }
.panel { background: white; border: 1px solid #dce5ef; border-radius: 14px; padding: 16px; min-width: 0; }
.search { align-items: end; }
.search-field { display: grid; gap: 4px; width: 220px; max-width: 100%; }
.table-wrap { margin-top: 12px; overflow: auto; }
table { width: 100%; border-collapse: collapse; font-size: 0.875rem; }
th, td { padding: 8px; text-align: left; border-bottom: 1px solid #e8edf3; }
.amount, .actions { white-space: nowrap; }
.amount { font-variant-numeric: tabular-nums; }
.actions, th:last-child { width: 1%; }
.fold { font: inherit; color: inherit; }
.fold span { margin-inline-end: 4px; }
.category-parent { background: #f3f6fa; }
.parent-name { padding-inline-start: 16px; }
.child { padding-inline-start: 48px; font-weight: normal; }
.status { padding: 20px 0; text-align: center; color: #526478; }
.error-row { margin-top: 12px; }
.error-row :deep(.el-alert) { flex: 1 1 12rem; }
</style>

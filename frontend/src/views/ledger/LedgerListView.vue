<script setup lang="ts">
import { ElAlert, ElButton, ElDialog, ElDropdown, ElDropdownItem, ElDropdownMenu, ElMessage } from 'element-plus'
import 'element-plus/es/components/message/style/css'
import { onMounted, ref } from 'vue'
import { getApiError } from '../../api/client'
import { listLedgers, trashLedger } from '../../api/ledgers'
import type { Ledger } from '../../api/ledgers'
import LedgerNameDialog from './LedgerNameDialog.vue'

const ledgers = ref<Ledger[]>([])
const loading = ref(true)
const loadError = ref('')
const showNameDialog = ref(false)
const ledgerToRename = ref<Ledger>()
const showDeleteDialog = ref(false)
const ledgerToDelete = ref<Ledger>()
const deleting = ref(false)
const deleteError = ref('')

async function loadLedgers() {
  loading.value = true
  loadError.value = ''
  try {
    ledgers.value = await listLedgers()
  } catch (error) {
    loadError.value = getApiError(error)?.data?.message || '账本加载失败，请检查连接后重试。'
  } finally {
    loading.value = false
  }
}

function displayCreatedAt(createdAt: string) {
  // 接口已统一输出北京时间，卡片只显示到分钟。
  return createdAt.slice(0, 16).replace('T', ' ')
}

function openNameDialog(ledger?: Ledger) {
  ledgerToRename.value = ledger
  showNameDialog.value = true
}

function handleLedgerCommand(command: string | number | object, ledger: Ledger) {
  if (command === 'rename') {
    openNameDialog(ledger)
  } else if (command === 'trash') {
    ledgerToDelete.value = ledger
    deleteError.value = ''
    showDeleteDialog.value = true
  }
}

function onLedgerSaved(ledger: Ledger, renamed: boolean) {
  // 先应用成功响应，列表重新拉取失败时也能展示已保存的账本。
  ledgers.value = renamed
    ? ledgers.value.map((item) => item.id === ledger.id ? ledger : item)
    : [ledger, ...ledgers.value]
  ElMessage.success({ message: renamed ? '账本修改成功' : '账本创建成功', placement: 'top', duration: 3000 })
  void loadLedgers()
}

async function confirmDelete() {
  const ledger = ledgerToDelete.value
  if (!ledger || deleting.value) return
  deleting.value = true
  deleteError.value = ''
  try {
    await trashLedger(ledger.id)
    // 服务端确认软删除后才移除卡片，避免请求失败时账本提前从列表消失。
    ledgers.value = ledgers.value.filter((item) => item.id !== ledger.id)
    showDeleteDialog.value = false
    ElMessage.success({ message: '账本已移至回收站', placement: 'top', duration: 3000 })
    void loadLedgers()
  } catch (error) {
    deleteError.value = getApiError(error)?.data?.message || '删除账本失败，请检查连接后重试。'
  } finally {
    deleting.value = false
  }
}

onMounted(loadLedgers)
</script>

<template>
  <section aria-label="账本列表" :aria-busy="loading">
    <p v-if="loading" role="status" class="list-status">正在加载账本…</p>
    <div v-else-if="loadError" class="load-error">
      <ElAlert :title="loadError" type="error" :closable="false" show-icon />
      <ElButton @click="loadLedgers">重试</ElButton>
    </div>

    <div class="ledger-grid">
      <button
        class="ledger-card new-ledger"
        type="button"
        :disabled="loading"
        @click="openNameDialog()"
      >
        <span><span aria-hidden="true">＋</span> 新建账本</span>
      </button>
      <article v-for="ledger in ledgers" :key="ledger.id" class="ledger-card existing-ledger">
        <RouterLink class="ledger-link" :to="{ name: 'transactions', params: { ledgerId: ledger.id } }">
          <h2>{{ ledger.name }}</h2>
          <p>创建于 <time :datetime="ledger.createdAt">{{ displayCreatedAt(ledger.createdAt) }}</time></p>
        </RouterLink>
        <ElDropdown trigger="click" class="ledger-actions" @command="handleLedgerCommand($event, ledger)">
          <button type="button" class="actions-trigger" :aria-label="`${ledger.name}的更多操作`">⋯</button>
          <template #dropdown>
            <ElDropdownMenu>
              <ElDropdownItem command="rename" :disabled="loading">编辑</ElDropdownItem>
              <ElDropdownItem command="trash" :disabled="loading">删除</ElDropdownItem>
            </ElDropdownMenu>
          </template>
        </ElDropdown>
      </article>
    </div>
    <p v-if="!loading && !loadError && ledgers.length === 0" role="status" class="list-status">暂无账本</p>
    <LedgerNameDialog v-model="showNameDialog" :ledger="ledgerToRename" @saved="onLedgerSaved" />
    <ElDialog
      v-model="showDeleteDialog"
      title="删除账本"
      width="min(420px, calc(100vw - 32px))"
      align-center
      :close-on-click-modal="!deleting"
      :close-on-press-escape="!deleting"
      :show-close="!deleting"
    >
      <p>确定要删除该账本吗？</p>
      <ElAlert v-if="deleteError" :title="deleteError" type="error" :closable="false" show-icon />
      <template #footer>
        <ElButton :disabled="deleting" @click="showDeleteDialog = false">取消</ElButton>
        <ElButton type="danger" :loading="deleting" @click="confirmDelete">确认删除</ElButton>
      </template>
    </ElDialog>
  </section>
</template>

<style scoped>
.ledger-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.ledger-card {
  min-height: 145px;
  box-sizing: border-box;
  border: 1px solid #dce5ef;
  border-radius: 14px;
  background: white;
}

.new-ledger {
  display: grid;
  place-content: center;
  gap: 4px;
  padding: 16px;
  border: 1px dashed #77a79e;
  background: #edf8f5;
  color: #135f55;
  font: inherit;
  font-weight: 700;
}

.new-ledger:not(:disabled) {
  cursor: pointer;
}

.new-ledger:not(:disabled):hover {
  background: #dff2ed;
}

.new-ledger:focus-visible {
  outline: 2px solid #12685d;
  outline-offset: 2px;
}

.existing-ledger {
  position: relative;
  display: flex;
}

.existing-ledger:hover {
  border-color: #77a79e;
}

.ledger-link {
  flex: 1;
  min-width: 0;
  padding: 20px;
  border-radius: inherit;
  color: inherit;
  text-decoration: none;
}

.ledger-link:focus-visible {
  outline: 2px solid #12685d;
  outline-offset: 2px;
}

.ledger-link h2 {
  margin: 0 30px 8px 0;
  font-size: 1.125rem;
  overflow-wrap: anywhere;
}

.ledger-link p,
.list-status {
  color: #526478;
  font-size: 0.875rem;
}

.ledger-link p {
  margin: 0;
}

.ledger-link time {
  white-space: nowrap;
}

.ledger-actions {
  position: absolute;
  top: 12px;
  right: 12px;
}

.actions-trigger {
  width: 32px;
  height: 32px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: #12283e;
  font: inherit;
  cursor: pointer;
}

.actions-trigger:hover,
.actions-trigger:focus-visible {
  background: #edf3f8;
}

.load-error {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}

@media (max-width: 1080px) {
  .ledger-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 540px) {
  .ledger-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>

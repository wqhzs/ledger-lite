<script setup lang="ts">
import { ElAlert, ElButton, ElDialog, ElDropdown, ElDropdownItem, ElDropdownMenu, ElMessage } from 'element-plus'
import 'element-plus/es/components/message/style/css'
import { onMounted, ref } from 'vue'
import { getApiError } from '../../api/client'
import { deleteTrashedLedger, listTrashedLedgers, restoreLedger } from '../../api/ledgers'
import type { TrashedLedger } from '../../api/ledgers'

type TrashAction = 'restore' | 'delete'

const ledgers = ref<TrashedLedger[]>([])
const loading = ref(true)
const loadError = ref('')
const showConfirmation = ref(false)
const pendingAction = ref<{ ledger: TrashedLedger; action: TrashAction }>()
const submitting = ref(false)
const submitError = ref('')

async function loadLedgers() {
  loading.value = true
  loadError.value = ''
  try {
    ledgers.value = await listTrashedLedgers()
  } catch (error) {
    loadError.value = getApiError(error)?.data?.message || '回收站加载失败，请检查连接后重试。'
  } finally {
    loading.value = false
  }
}

function handleLedgerCommand(action: unknown, ledger: TrashedLedger) {
  if (action !== 'restore' && action !== 'delete') return
  pendingAction.value = { ledger, action }
  submitError.value = ''
  showConfirmation.value = true
}

async function confirmAction() {
  const pending = pendingAction.value
  if (!pending || submitting.value) return

  submitting.value = true
  submitError.value = ''
  const restoring = pending.action === 'restore'
  try {
    if (restoring) {
      await restoreLedger(pending.ledger.id)
    } else {
      await deleteTrashedLedger(pending.ledger.id)
    }
    ledgers.value = ledgers.value.filter((ledger) => ledger.id !== pending.ledger.id)
    showConfirmation.value = false
    ElMessage.success({ message: restoring ? '账本已恢复' : '账本已彻底删除', placement: 'top' })
    void loadLedgers()
  } catch (error) {
    const response = getApiError(error)
    if (response?.data?.code === 'RESOURCE_NOT_FOUND') {
      // 列表加载后账本可能已到期，或已在另一个会话中处理。
      showConfirmation.value = false
      ElMessage.warning({ message: '该账本已不在回收站，正在刷新列表。', placement: 'top' })
      void loadLedgers()
    } else {
      submitError.value = response?.data?.message || '操作失败，请检查连接后重试。'
    }
  } finally {
    submitting.value = false
  }
}

onMounted(loadLedgers)
</script>

<template>
  <section aria-label="账本回收站" :aria-busy="loading">
    <p class="list-status retention-note">删除的账本保留 30 天，期间可恢复或彻底删除。</p>
    <p v-if="loading" role="status" class="list-status">正在加载回收站…</p>
    <div v-else-if="loadError" class="load-error">
      <ElAlert :title="loadError" type="error" :closable="false" show-icon />
      <ElButton @click="loadLedgers">重试</ElButton>
    </div>

    <div v-if="ledgers.length" class="ledger-grid">
      <article v-for="ledger in ledgers" :key="ledger.id" class="ledger-card trashed-ledger">
        <h2>{{ ledger.name }}</h2>
        <p class="list-status">
          删除于 <time :datetime="ledger.deletedAt">{{ ledger.deletedAt.slice(0, 16).replace('T', ' ') }}</time>
          <br />
          剩余 {{ ledger.remainingDays }} 天
        </p>
        <ElDropdown trigger="click" class="ledger-actions" @command="handleLedgerCommand($event, ledger)">
          <button type="button" class="actions-trigger" :aria-label="`${ledger.name}的更多操作`">⋯</button>
          <template #dropdown>
            <ElDropdownMenu>
              <ElDropdownItem command="restore" :disabled="loading || !!loadError">恢复</ElDropdownItem>
              <ElDropdownItem command="delete" :disabled="loading || !!loadError">彻底删除</ElDropdownItem>
            </ElDropdownMenu>
          </template>
        </ElDropdown>
      </article>
    </div>
    <p v-else-if="!loading && !loadError" role="status" class="list-status">回收站为空</p>

    <ElDialog
      v-model="showConfirmation"
      :title="pendingAction?.action === 'restore' ? '恢复账本' : '彻底删除账本'"
      width="min(420px, calc(100vw - 32px))"
      align-center
      :close-on-click-modal="!submitting"
      :close-on-press-escape="!submitting"
      :show-close="!submitting"
    >
      <p v-if="pendingAction?.action === 'restore'">确定恢复「{{ pendingAction.ledger.name }}」吗？</p>
      <p v-else>确定彻底删除「{{ pendingAction?.ledger.name }}」及全部数据吗？此操作不可恢复。</p>
      <ElAlert v-if="submitError" :title="submitError" type="error" :closable="false" show-icon />
      <template #footer>
        <ElButton :disabled="submitting" @click="showConfirmation = false">取消</ElButton>
        <ElButton
          :type="pendingAction?.action === 'restore' ? 'primary' : 'danger'"
          :loading="submitting"
          @click="confirmAction"
        >
          {{ pendingAction?.action === 'restore' ? '确认恢复' : '彻底删除' }}
        </ElButton>
      </template>
    </ElDialog>
  </section>
</template>

<style scoped src="./ledgerCards.css"></style>
<style scoped>
.retention-note {
  margin: 0 0 16px;
}

.trashed-ledger {
  position: relative;
  padding: 20px;
}

.trashed-ledger h2 {
  margin: 0 30px 8px 0;
  font-size: 1.125rem;
  overflow-wrap: anywhere;
}

.trashed-ledger p {
  margin: 0 0 12px;
  line-height: 1.6;
}

.trashed-ledger time {
  white-space: nowrap;
}

.list-status {
  color: #526478;
  font-size: 0.875rem;
}

.load-error {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}
</style>

<script setup lang="ts">
import { ElAlert, ElButton, ElDropdown, ElDropdownItem, ElDropdownMenu, ElMessage } from 'element-plus'
import 'element-plus/es/components/message/style/css'
import { onMounted, ref } from 'vue'
import { getApiError } from '../../api/client'
import { listLedgers } from '../../api/ledgers'
import type { Ledger } from '../../api/ledgers'
import CreateLedgerDialog from './CreateLedgerDialog.vue'

const ledgers = ref<Ledger[]>([])
const loading = ref(true)
const loadError = ref('')
const showCreateDialog = ref(false)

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

function onLedgerCreated(ledger: Ledger) {
  ledgers.value = [ledger, ...ledgers.value]
  ElMessage.success({ message: '账本创建成功', placement: 'top', duration: 3000 })
  void loadLedgers()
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
        @click="showCreateDialog = true"
      >
        <span><span aria-hidden="true">＋</span> 新建账本</span>
      </button>
      <article v-for="ledger in ledgers" :key="ledger.id" class="ledger-card existing-ledger">
        <RouterLink class="ledger-link" :to="{ name: 'transactions', params: { ledgerId: ledger.id } }">
          <h2>{{ ledger.name }}</h2>
          <p>创建于 <time :datetime="ledger.createdAt">{{ displayCreatedAt(ledger.createdAt) }}</time></p>
        </RouterLink>
        <ElDropdown trigger="click" class="ledger-actions">
          <button type="button" class="actions-trigger" :aria-label="`${ledger.name}的更多操作`">⋯</button>
          <template #dropdown>
            <ElDropdownMenu>
              <ElDropdownItem disabled>编辑</ElDropdownItem>
              <ElDropdownItem disabled>删除</ElDropdownItem>
            </ElDropdownMenu>
          </template>
        </ElDropdown>
      </article>
    </div>
    <p v-if="!loading && !loadError && ledgers.length === 0" role="status" class="list-status">暂无账本</p>
    <CreateLedgerDialog v-model="showCreateDialog" @created="onLedgerCreated" />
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

<script setup lang="ts">
import { ElAlert, ElButton, ElDialog, ElDropdown, ElDropdownItem, ElDropdownMenu } from 'element-plus'
import 'element-plus/es/components/dialog/style/css'
import 'element-plus/es/components/dropdown/style/css'
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { logoutAccount } from '../api/accounts'
import { getApiError } from '../api/client'
import { getLedger } from '../api/ledgers'
import AppBrand from '../components/AppBrand.vue'
import { sessionChannel, useSessionStore } from '../stores/session'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const collapsed = ref(false)
const showLogoutDialog = ref(false)
const loggingOut = ref(false)
const logoutError = ref('')
const ledgerId = computed(() => typeof route.params.ledgerId === 'string' ? route.params.ledgerId : undefined)
const ledgerName = ref('')
const pageTitle = computed(() => ledgerName.value
  ? `${ledgerName.value} / ${route.meta.title}`
  : route.meta.title)

watch(ledgerId, async (id, _previous, onCleanup) => {
  ledgerName.value = ''
  if (!id) return
  const request = new AbortController()
  onCleanup(() => request.abort())
  try {
    const ledger = await getLedger(id, request.signal)
    if (!request.signal.aborted) ledgerName.value = ledger.name
  } catch {
    // 当前模块负责展示账本加载失败，导航标题仍保留页面名称。
  }
}, { immediate: true })

const ledgerModules = [
  { name: 'transactions', icon: '≡', label: '流水' },
  { name: 'categories', icon: '▤', label: '分类' },
  { name: 'statistics', icon: '◫', label: '统计' },
]

function handleAccountCommand(command: string | number | object) {
  if (command === 'account') {
    void router.push({ name: 'account' })
  } else if (command === 'logout') {
    logoutError.value = ''
    showLogoutDialog.value = true
  }
}

async function confirmLogout() {
  if (loggingOut.value) return
  loggingOut.value = true
  logoutError.value = ''
  try {
    await logoutAccount()
    showLogoutDialog.value = false
    session.clear()
    sessionChannel.postMessage('logout')
  } catch (error) {
    logoutError.value = getApiError(error)?.data?.message || '退出登录失败，请检查连接后重试。'
  } finally {
    loggingOut.value = false
  }
}
</script>

<template>
  <div class="workspace" :class="{ collapsed }">
    <aside class="sidebar">
      <AppBrand class="sidebar-brand" />
      <nav aria-label="主导航" class="navigation">
        <RouterLink
          :to="{ name: 'ledgers' }"
          class="navigation-item"
          :aria-label="ledgerId ? '返回账本列表' : '我的账本'"
          :title="ledgerId ? '返回账本列表' : '我的账本'"
        >
          <span class="icon" aria-hidden="true">▦</span>
          <span class="label">{{ ledgerId ? '返回账本列表' : '我的账本' }}</span>
        </RouterLink>
        <template v-if="ledgerId">
          <RouterLink
            v-for="item in ledgerModules"
            :key="item.name"
            :to="{ name: item.name, params: { ledgerId } }"
            class="navigation-item"
            :aria-label="item.label"
            :title="item.label"
          >
            <span class="icon" aria-hidden="true">{{ item.icon }}</span>
            <span class="label">{{ item.label }}</span>
          </RouterLink>
        </template>
        <RouterLink v-else :to="{ name: 'trash' }" class="navigation-item" aria-label="回收站" title="回收站">
          <span class="icon" aria-hidden="true">♲</span>
          <span class="label">回收站</span>
        </RouterLink>
      </nav>
      <button
        class="navigation-item toggle-navigation"
        type="button"
        :aria-label="collapsed ? '展开导航' : '收起导航'"
        :title="collapsed ? '展开导航' : '收起导航'"
        :aria-expanded="!collapsed"
        @click="collapsed = !collapsed"
      >
        <span class="icon" aria-hidden="true">◧</span>
        <span class="label">{{ collapsed ? '展开导航' : '收起导航' }}</span>
      </button>
    </aside>

    <div class="workspace-body">
      <header class="topbar">
        <h1 id="page-title">{{ pageTitle }}</h1>
        <ElDropdown trigger="click" @command="handleAccountCommand">
          <button type="button" class="account-trigger" aria-label="账号菜单">
            <span aria-hidden="true">◉</span>
            <span>{{ session.account?.accountName ?? '账号' }}</span>
          </button>
          <template #dropdown>
            <ElDropdownMenu>
              <ElDropdownItem command="account">账号设置</ElDropdownItem>
              <ElDropdownItem command="logout">退出登录</ElDropdownItem>
            </ElDropdownMenu>
          </template>
        </ElDropdown>
      </header>
      <main class="content" aria-labelledby="page-title">
        <RouterView v-slot="{ Component, route: activeRoute }">
          <!-- 切换账本时重建流水页，避免上一个账本的筛选、勾选和迟到响应混入当前页。 -->
          <component :is="Component" :key="activeRoute.name === 'transactions' || activeRoute.name === 'categories' ? ledgerId : undefined" />
        </RouterView>
      </main>
    </div>
    <ElDialog
      v-model="showLogoutDialog"
      title="退出登录"
      width="min(420px, calc(100vw - 32px))"
      :close-on-click-modal="!loggingOut"
      :close-on-press-escape="!loggingOut"
      :show-close="!loggingOut"
    >
      <p>确定退出当前会话吗？</p>
      <ElAlert v-if="logoutError" :title="logoutError" type="error" :closable="false" />
      <template #footer>
        <ElButton :disabled="loggingOut" @click="showLogoutDialog = false">取消</ElButton>
        <ElButton class="auth-action" type="primary" :loading="loggingOut" @click="confirmLogout">确认退出</ElButton>
      </template>
    </ElDialog>
  </div>
</template>

<style scoped>
.workspace {
  --sidebar-width: min(228px, 38vw);
  display: grid;
  grid-template-columns: var(--sidebar-width) minmax(0, 1fr);
  min-height: 100dvh;
  background: #f3f6fa;
}

.workspace.collapsed {
  --sidebar-width: 70px;
}

.sidebar {
  position: sticky;
  top: 0;
  display: flex;
  flex-direction: column;
  box-sizing: border-box;
  height: 100dvh;
  padding: 22px 14px 16px;
  background: #10283f;
  color: white;
}

.sidebar-brand {
  padding-left: 2px;
  margin-bottom: 20px;
}

.navigation {
  display: grid;
  gap: 8px;
}

.navigation-item {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  min-height: 40px;
  padding: 8px;
  box-sizing: border-box;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: #dbe7f2;
  font: inherit;
  text-align: left;
  text-decoration: none;
}

.navigation-item:hover,
.router-link-exact-active {
  background: #25455d;
  color: white;
}

.icon {
  flex: 0 0 24px;
  text-align: center;
}

.label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.collapsed .label,
.collapsed :deep(.brand-name) {
  display: none;
}

.toggle-navigation {
  margin-top: auto;
  cursor: pointer;
}

.topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 32px;
  border-bottom: 1px solid #dce5ef;
  background: white;
}

.topbar h1 {
  margin: 0;
  font: inherit;
  overflow-wrap: anywhere;
}

.account-trigger {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 5px 10px;
  border: 0;
  border-radius: 8px;
  background: #edf3f8;
  color: #12283e;
  font: inherit;
  white-space: nowrap;
  cursor: pointer;
}

.content {
  max-width: 1440px;
  margin-inline: auto;
  padding: 32px;
  box-sizing: border-box;
}

@media (max-width: 800px) {
  .topbar,
  .content {
    padding-inline: 16px;
  }
}

@media (max-width: 540px) {
  .sidebar {
    padding-inline: 6px;
  }

  .sidebar-brand {
    padding-left: 3px;
  }

  .workspace.collapsed {
    --sidebar-width: 55px;
  }
}
</style>

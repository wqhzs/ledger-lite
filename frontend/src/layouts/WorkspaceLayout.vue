<script setup>
import { ElDropdown, ElDropdownItem, ElDropdownMenu } from 'element-plus'
import 'element-plus/es/components/dropdown/style/css'
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getCurrentAccount } from '../api/accounts'
import AppBrand from '../components/AppBrand.vue'
import { useSessionStore } from '../stores/session'

const route = useRoute()
const router = useRouter()
const session = useSessionStore()
const collapsed = ref(false)
const ledgerId = computed(() => route.params.ledgerId)
const pageTitle = computed(() => ledgerId.value
  ? `账本 ${ledgerId.value} / ${route.meta.title}`
  : route.meta.title)

const ledgerModules = [
  { name: 'transactions', icon: '≡', label: '流水' },
  { name: 'categories', icon: '▤', label: '分类' },
  { name: 'statistics', icon: '◫', label: '统计' },
]

onMounted(async () => {
  if (session.account) return
  try {
    session.account = await getCurrentAccount()
  } catch {
    // 公共布局在会话缺失或服务暂时不可用时仍可显示。
  }
})

function openAccountPage(name) {
  router.push({ name })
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
        <ElDropdown trigger="click" @command="openAccountPage">
          <button type="button" class="account-trigger" aria-label="账号菜单">
            <span aria-hidden="true">◉</span>
            <span>{{ session.account?.accountName ?? '账号' }}</span>
          </button>
          <template #dropdown>
            <ElDropdownMenu>
              <ElDropdownItem command="account">账号设置</ElDropdownItem>
              <ElDropdownItem v-if="!session.account" command="login">登录</ElDropdownItem>
              <ElDropdownItem disabled>退出登录</ElDropdownItem>
            </ElDropdownMenu>
          </template>
        </ElDropdown>
      </header>
      <main class="content" aria-labelledby="page-title">
        <RouterView />
      </main>
    </div>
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

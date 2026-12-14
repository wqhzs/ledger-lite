import { createRouter, createWebHistory } from 'vue-router'
import AuthLayout from '../layouts/AuthLayout.vue'
import WorkspaceLayout from '../layouts/WorkspaceLayout.vue'
import { getCurrentAccount } from '../api/accounts'
import { useSessionStore } from '../stores/session'
import LoginView from '../views/account/LoginView.vue'
import RegisterView from '../views/account/RegisterView.vue'
import LedgerListView from '../views/ledger/LedgerListView.vue'
import SetupView from '../views/SetupView.vue'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    requiresSession?: boolean
  }
}

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      component: WorkspaceLayout,
      meta: { requiresSession: true },
      children: [
        { path: '', redirect: { name: 'ledgers' } },
        { path: 'ledgers', name: 'ledgers', component: LedgerListView, meta: { title: '我的账本' } },
        {
          path: 'trash', name: 'trash', component: () => import('../views/ledger/TrashedLedgerListView.vue'),
          meta: { title: '账本回收站' },
        },
        {
          path: 'account', name: 'account', component: () => import('../views/account/AccountSettingsView.vue'),
          meta: { title: '账号设置' },
        },
        {
          path: 'ledgers/:ledgerId',
          redirect: (to) => ({ name: 'transactions', params: to.params }),
          children: [
            {
              path: 'transactions', name: 'transactions', component: () => import('../views/entry/EntryListView.vue'),
              props: true, meta: { title: '收支流水' },
            },
            {
              path: 'categories', name: 'categories', component: () => import('../views/category/CategoryListView.vue'),
              props: true, meta: { title: '分类管理' },
            },
            {
              path: 'statistics', name: 'statistics', component: () => import('../views/statistics/StatisticsView.vue'),
              props: true, meta: { title: '统计分析' },
            },
          ],
        },
      ],
    },
    {
      path: '/',
      component: AuthLayout,
      children: [
        { path: 'login', name: 'login', component: LoginView, meta: { title: '登录简账' } },
        { path: 'register', name: 'register', component: RegisterView, meta: { title: '创建账号' } },
      ],
    },
    { path: '/setup', name: 'setup', component: SetupView },
    { path: '/:pathMatch(.*)*', redirect: { name: 'ledgers' } },
  ],
})

router.beforeEach(async (to) => {
  if (!to.meta.requiresSession) return

  const session = useSessionStore()
  if (session.account) return
  try {
    // 刷新时通过 HttpOnly Cookie 恢复账号，保留已打开的账本路由。
    session.account = await getCurrentAccount()
  } catch {
    return { name: 'login' }
  }
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · 简账` : '简账'
})

import { createRouter, createWebHistory } from 'vue-router'
import AuthLayout from '../layouts/AuthLayout.vue'
import WorkspaceLayout from '../layouts/WorkspaceLayout.vue'
import RegisterView from '../views/account/RegisterView.vue'
import EmptyPage from '../views/EmptyPage.vue'
import SetupView from '../views/SetupView.vue'

export const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      component: WorkspaceLayout,
      children: [
        { path: '', redirect: { name: 'ledgers' } },
        { path: 'ledgers', name: 'ledgers', component: EmptyPage, meta: { title: '我的账本' } },
        { path: 'trash', name: 'trash', component: EmptyPage, meta: { title: '账本回收站' } },
        { path: 'account', name: 'account', component: EmptyPage, meta: { title: '账号设置' } },
        {
          path: 'ledgers/:ledgerId',
          redirect: (to) => ({ name: 'transactions', params: to.params }),
          children: [
            { path: 'transactions', name: 'transactions', component: EmptyPage, meta: { title: '收支流水' } },
            { path: 'categories', name: 'categories', component: EmptyPage, meta: { title: '分类管理' } },
            { path: 'statistics', name: 'statistics', component: EmptyPage, meta: { title: '统计分析' } },
          ],
        },
      ],
    },
    {
      path: '/',
      component: AuthLayout,
      children: [
        { path: 'login', name: 'login', component: EmptyPage, meta: { title: '登录简账' } },
        { path: 'register', name: 'register', component: RegisterView, meta: { title: '创建账号' } },
      ],
    },
    { path: '/setup', name: 'setup', component: SetupView },
    { path: '/:pathMatch(.*)*', redirect: { name: 'ledgers' } },
  ],
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · 简账` : '简账'
})

import { createPinia } from 'pinia'
import { createApp, watch } from 'vue'
import 'element-plus/es/components/alert/style/css'
import 'element-plus/es/components/button/style/css'
import App from './App.vue'
import { resetCsrfToken } from './api/client'
import { router } from './router'
import { sessionChannel, useSessionStore } from './stores/session'

const pinia = createPinia()
createApp(App)
  .use(pinia)
  .use(router)
  .mount('#app')

const session = useSessionStore(pinia)
watch(() => session.account, (account) => {
  if (!account && router.currentRoute.value.meta.requiresSession) {
    void router.replace({ name: 'login' })
  }
})

sessionChannel.addEventListener('message', (event) => {
  if (event.data === 'logout') {
    resetCsrfToken()
    session.clear()
  }
})

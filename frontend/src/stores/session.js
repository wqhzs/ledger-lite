import { defineStore } from 'pinia'
import { ref } from 'vue'

export const useSessionStore = defineStore('session', () => {
  const account = ref(null)

  function clear() {
    account.value = null
  }

  return { account, clear }
})

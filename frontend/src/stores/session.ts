import { defineStore } from 'pinia'
import { ref } from 'vue'
import type { Account } from '../api/accounts'

export const sessionChannel = new BroadcastChannel('ledger-lite-session')

export const useSessionStore = defineStore('session', () => {
  const account = ref<Account | null>(null)

  function clear() {
    account.value = null
  }

  return { account, clear }
})

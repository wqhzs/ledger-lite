import { requestApi } from './client'

export interface Ledger {
  id: string
  name: string
  createdAt: string
}

export async function listLedgers(): Promise<Ledger[]> {
  const { items } = await requestApi<{ items: Ledger[] }>({ url: '/ledgers' })
  return items
}

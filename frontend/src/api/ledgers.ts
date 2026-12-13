import { requestApi } from './client'

export interface Ledger {
  id: string
  name: string
  createdAt: string
}

export interface TrashedLedger {
  id: string
  name: string
  deletedAt: string
  remainingDays: number
}

export async function listLedgers(): Promise<Ledger[]> {
  const { items } = await requestApi<{ items: Ledger[] }>({ url: '/ledgers' })
  return items
}

export function createLedger(name: string): Promise<Ledger> {
  return requestApi<Ledger, { name: string }>({ method: 'post', url: '/ledgers', data: { name } })
}

export function getLedger(ledgerId: string, signal: AbortSignal): Promise<Ledger> {
  return requestApi({ url: `/ledgers/${ledgerId}`, signal })
}

export function renameLedger(ledgerId: string, name: string): Promise<Ledger> {
  return requestApi<Ledger, { name: string }>({ method: 'patch', url: `/ledgers/${ledgerId}`, data: { name } })
}

export function trashLedger(ledgerId: string): Promise<null> {
  return requestApi<null>({ method: 'delete', url: `/ledgers/${ledgerId}` })
}

export async function listTrashedLedgers(): Promise<TrashedLedger[]> {
  const { items } = await requestApi<{ items: TrashedLedger[] }>({ url: '/trashed-ledgers' })
  return items
}

export function restoreLedger(ledgerId: string): Promise<Ledger> {
  return requestApi({ method: 'post', url: `/trashed-ledgers/${ledgerId}/restorations` })
}

export function deleteTrashedLedger(ledgerId: string): Promise<null> {
  return requestApi({ method: 'delete', url: `/trashed-ledgers/${ledgerId}` })
}

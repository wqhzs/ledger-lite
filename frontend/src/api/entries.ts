import { requestApi } from './client'

export type EntryType = 0 | 1

export interface Entry {
  id: string
  entryType: EntryType
  amount: string
  categoryId: string
  categoryName: string
  occurredAt: string
  remark: string | null
}

export interface EntryForm {
  categoryId: string
  amount: string
  occurredAt: string
  remark: string | null
}

export interface EntryFilters {
  keyword?: string
  startDate?: string
  endDate?: string
  entryType?: EntryType
  categoryId?: string
}

export interface EntryPage {
  items: Entry[]
  page: number
  pageSize: number
  total: number
  totalPages: number
  summary: { balance: string; income: string; expense: string }
}

export interface CategoryNode {
  id: string
  entryType: EntryType
  name: string
  children: Array<{ id: string; name: string }>
}

export function getEntries(ledgerId: string, filters: EntryFilters, page: number): Promise<EntryPage> {
  return requestApi({ url: `/ledgers/${ledgerId}/entries`, params: { ...filters, page } })
}

export async function getCategoryTree(ledgerId: string, entryType: EntryType): Promise<CategoryNode[]> {
  const { items } = await requestApi<{ items: CategoryNode[] }>({
    url: `/ledgers/${ledgerId}/categories`, params: { entryType },
  })
  return items
}

export function createEntry(ledgerId: string, form: EntryForm & { entryType: EntryType }): Promise<Entry> {
  return requestApi({ method: 'post', url: `/ledgers/${ledgerId}/entries`, data: form })
}

export function updateEntry(ledgerId: string, entryId: string, form: EntryForm): Promise<Entry> {
  return requestApi({ method: 'patch', url: `/ledgers/${ledgerId}/entries/${entryId}`, data: form })
}

export function deleteEntry(ledgerId: string, entryId: string): Promise<null> {
  return requestApi({ method: 'delete', url: `/ledgers/${ledgerId}/entries/${entryId}` })
}

export async function selectEntries(ledgerId: string, filters: EntryFilters): Promise<string[]> {
  const { entryIds } = await requestApi<{ entryIds: string[] }, EntryFilters>({
    method: 'post', url: `/ledgers/${ledgerId}/entry-selections`, data: filters,
  })
  return entryIds
}

export async function deleteEntries(ledgerId: string, entryIds: string[]): Promise<number> {
  const { deletedCount } = await requestApi<{ deletedCount: number }, { entryIds: string[] }>({
    method: 'post', url: `/ledgers/${ledgerId}/entry-deletions`, data: { entryIds },
  })
  return deletedCount
}

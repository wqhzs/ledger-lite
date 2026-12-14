import { client, requestApi } from './client'

const xlsxType = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'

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

export function getEntries(ledgerId: string, filters: EntryFilters, page: number): Promise<EntryPage> {
  return requestApi({ url: `/ledgers/${ledgerId}/entries`, params: { ...filters, page } })
}

export async function exportEntries(ledgerId: string, filters: EntryFilters) {
  const { data, headers } = await client.get<Blob>(`/ledgers/${ledgerId}/entries/export`, {
    params: filters,
    responseType: 'blob',
    timeout: 0,
  })
  if (headers['content-type'] !== xlsxType || !data.size) {
    throw new Error('服务未返回有效的 Excel 文件')
  }
  const disposition = String(headers['content-disposition'] ?? '')
  const encodedName = /filename\*=UTF-8''([^;]+)/i.exec(disposition)?.[1]
  const fallbackName = /filename="([^"]+)"/i.exec(disposition)?.[1] ?? 'ledger_entries.xlsx'
  return {
    file: data,
    filename: encodedName ? decodeURIComponent(encodedName) : fallbackName,
    containsTextAmounts: headers['x-contains-text-amounts'] === 'true',
  }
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

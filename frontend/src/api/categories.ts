import { requestApi } from './client'
import type { EntryType } from './entries'

export interface Category {
  id: string
  parentCategoryId: string | null
  entryType: EntryType
  name: string
}

export interface CategoryTreeItem extends Category {
  amount: string
}

export interface CategoryNode extends CategoryTreeItem {
  children: CategoryTreeItem[]
}

export async function getCategoryTree(ledgerId: string, entryType: EntryType, signal?: AbortSignal): Promise<CategoryNode[]> {
  const config = { url: `/ledgers/${ledgerId}/categories`, params: { entryType } }
  const { items } = await requestApi<{ items: CategoryNode[] }>(signal ? { ...config, signal } : config)
  return items
}

export function createCategory(ledgerId: string, data: Omit<Category, 'id'>): Promise<Category> {
  return requestApi({ method: 'post', url: `/ledgers/${ledgerId}/categories`, data })
}

export function updateCategory(ledgerId: string, categoryId: string, data: { name?: string; parentCategoryId?: string }): Promise<Category> {
  return requestApi({ method: 'patch', url: `/ledgers/${ledgerId}/categories/${categoryId}`, data })
}

export function deleteCategory(ledgerId: string, categoryId: string): Promise<null> {
  return requestApi({ method: 'delete', url: `/ledgers/${ledgerId}/categories/${categoryId}` })
}

import { requestApi } from './client'
import type { EntryType } from './entries'

export interface StatisticsSummary {
  income: string
  expense: string
  balance: string
}

export interface CategoryShare {
  categoryId: string
  categoryName: string
  amount: string
  ratio: string
}

export interface TrendMonth {
  month: string
  income: string
  expense: string
}

export function getMonthlySummary(ledgerId: string, month: string, signal: AbortSignal) {
  return requestApi<{ month: string; summary: StatisticsSummary }>({
    url: `/ledgers/${ledgerId}/statistics/monthly-summary`, params: { month }, signal,
  })
}

export function getLifetimeSummary(ledgerId: string, signal: AbortSignal) {
  return requestApi<{ summary: StatisticsSummary }>({
    url: `/ledgers/${ledgerId}/statistics/lifetime-summary`, signal,
  })
}

export function getCategoryBreakdown(ledgerId: string, month: string, entryType: EntryType, signal: AbortSignal) {
  return requestApi<{ month: string; entryType: EntryType; totalAmount: string; items: CategoryShare[] }>({
    url: `/ledgers/${ledgerId}/statistics/category-breakdown`, params: { month, entryType }, signal,
  })
}

export function getMonthlyTrend(ledgerId: string, year: string, signal: AbortSignal) {
  return requestApi<{ year: string; items: TrendMonth[] }>({
    url: `/ledgers/${ledgerId}/statistics/monthly-trend`, params: { year }, signal,
  })
}

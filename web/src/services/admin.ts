import type { Page } from '../models/reading'
import { request, requestData } from './request'

export interface ManagedUser {
  id: string
  username: string
  role: string
  banned: boolean
  bannedUntil?: string | null
}

export async function fetchUsers(page: number, signal: AbortSignal) {
  const result = await requestData<Page<ManagedUser>>('/users/admin', { signal, params: { page, size: 10 } }, true)
  return { ...result, records: result.records.map(item => ({ ...item, id: String(item.id) })) }
}

export function changeBan(id: string, banned: boolean) {
  return request(`/users/admin/${id}/ban`, {
    method: banned ? 'POST' : 'DELETE',
    params: banned ? { durationSeconds: 86_400 } : undefined,
  }, true)
}

export function grantAdmin(username: string) {
  return request('/users/grant-admin', { method: 'POST', data: new URLSearchParams({ username }) }, true)
}

export interface DashboardDateRange {
  startDate: string
  endDate: string
}

interface DashboardOverview {
  books: number
  tags: number
  users: number
  reviews: number
  rankings: { id: string; title: string; averageScore: number }[]
  apiActivity: { requests: number; errors: number; logins: number }
  reviewTrend: { date: string; count: number }[]
  tagDistribution: { name: string; bookCount: number }[]
  period: DashboardDateRange & { today: string }
}

export function fetchDashboard(signal: AbortSignal, range?: DashboardDateRange) {
  return requestData<DashboardOverview>('/dashboard/admin/overview', { signal, params: range }, true)
}

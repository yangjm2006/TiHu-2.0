import { demoMode } from '../demo/mode'
import type { Bottle, BottleOverview, BottleReader, BottleStatus } from '../models/bottle'
import type { Page } from '../models/reading'
import { request, requestData } from './request'

function normalize(bottle: Bottle): Bottle {
  return {
    ...bottle,
    id: String(bottle.id),
    book: { ...bottle.book, id: String(bottle.book.id) },
    note: bottle.note || null,
    reply: bottle.reply || null,
  }
}

/** 我的漂流瓶：手里的、扔出去的、回过的。读过之后新回信就算看过了。 */
export async function fetchBottles(signal?: AbortSignal): Promise<BottleOverview> {
  if (demoMode) return (await import('../demo/bottles')).demoOverview()
  const data = await requestData<BottleOverview>('/bottles', { signal }, true)
  return {
    ...data,
    holding: data.holding ? normalize(data.holding) : null,
    thrown: data.thrown.map(normalize),
    found: data.found.map(normalize),
  }
}

/** 把一句书摘装进瓶子扔进湖里。 */
export async function throwBottle(bookId: string, quote: string, note: string): Promise<Bottle> {
  const cleanNote = note.trim() || null
  if (demoMode) return (await import('../demo/bottles')).demoThrow(bookId, quote.trim(), cleanNote)
  return normalize(await requestData<Bottle>('/bottles', {
    method: 'POST', data: { bookId, quote: quote.trim(), note: cleanNote },
  }, true))
}

/** 从湖里随机捞一个瓶子。 */
export async function pickBottle(): Promise<Bottle> {
  if (demoMode) return (await import('../demo/bottles')).demoPick()
  return normalize(await requestData<Bottle>('/bottles/pick', { method: 'POST' }, true))
}

export async function replyBottle(id: string, reply: string): Promise<Bottle> {
  if (demoMode) return (await import('../demo/bottles')).demoReply(id, reply.trim())
  return normalize(await requestData<Bottle>(`/bottles/${id}/reply`, { method: 'POST', data: { reply: reply.trim() } }, true))
}

/** 不回了，放回湖里（它不会再漂回来）。 */
export async function releaseBottle(id: string) {
  if (demoMode) return (await import('../demo/bottles')).demoRelease(id)
  await request(`/bottles/${id}/release`, { method: 'POST' }, true)
}

/** 举报：捞到的人举报书摘，投放者举报回信。 */
export async function reportBottle(id: string, reason: string) {
  if (demoMode) return (await import('../demo/bottles')).demoReport(id)
  await request(`/bottles/${id}/report`, { method: 'POST', data: { reason: reason.trim() || null } }, true)
}

/** 投放者收回还在漂的瓶子。 */
export async function withdrawBottle(id: string) {
  if (demoMode) return (await import('../demo/bottles')).demoWithdraw(id)
  await request(`/bottles/${id}`, { method: 'DELETE' }, true)
}

/* ---------- 管理员 ---------- */

export interface ManagedBottle {
  id: string
  bookId: string
  bookTitle: string | null
  quote: string
  note: string | null
  reply: string | null
  status: BottleStatus
  reportCount: number
  sender: BottleReader | null
  finder: BottleReader | null
  createTime: string
  reports: { username: string | null; target: 'QUOTE' | 'REPLY'; reason: string | null; time: string }[]
}

export async function fetchManagedBottles(filter: 'reported' | 'all', page: number, signal: AbortSignal): Promise<Page<ManagedBottle>> {
  if (demoMode) return { records: [], total: 0, pages: 0 }
  const result = await requestData<Page<ManagedBottle>>('/bottles/admin', { signal, params: { filter, page, size: 10 } }, true)
  return { ...result, records: result.records.map(item => ({ ...item, id: String(item.id), bookId: String(item.bookId) })) }
}

export function moderateBottle(id: string, action: 'remove' | 'restore' | 'drop-reply') {
  return request(`/bottles/admin/${id}/${action}`, { method: 'POST' }, true)
}

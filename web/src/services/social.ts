import type { Page } from '../models/reading'
import type { ChatMessage, ConnectionKind, Conversation, FeedItem, Reader, ReaderProfile } from '../models/social'
import { request, requestData, subscribeToUpdates } from './request'

function normalizeReader(reader: Reader): Reader {
  return { ...reader, id: String(reader.id) }
}

export function findReader(username: string, signal?: AbortSignal) {
  return requestData<Reader>('/readers/search', { signal, params: { username } }, true)
}

export function fetchReader(id: string, signal: AbortSignal) {
  return requestData<ReaderProfile>(`/readers/${id}`, { signal }, true)
}

export async function fetchConnections(query: { id?: string; kind: ConnectionKind }, page: number, signal: AbortSignal) {
  const scope = query.id ? `/follows/user/${query.id}` : '/follows'
  const data = await requestData<Page<{ followerId: string; followeeId: string; userInfo: Reader | null }>>(
    `${scope}/${query.kind}`, { signal, params: { page, size: 12 } }, true,
  )
  return {
    ...data,
    records: data.records.map(item => ({
      id: String(query.kind === 'followers' ? item.followerId : item.followeeId),
      reader: item.userInfo ? normalizeReader(item.userInfo) : null,
    })),
  }
}

export function setFollowing(followeeId: string, following: boolean) {
  return request('/follows', { method: following ? 'POST' : 'DELETE', params: { followeeId } }, true)
}

export async function fetchConversations(signal: AbortSignal) {
  const result = await requestData<Page<Conversation>>('/messages/conversations', { signal }, true)
  return result.records.map(item => ({
    ...item,
    peerUser: item.peerUser ? normalizeReader(item.peerUser) : null,
    unreadCount: Number(item.unreadCount ?? 0),
  }))
}

export function fetchMessages(peerId: string | undefined, page: number, signal: AbortSignal): Promise<Page<ChatMessage>> {
  if (!peerId) return Promise.resolve({ records: [], pages: 0, total: 0 })
  return requestData<Page<ChatMessage>>(`/messages/conversation/${peerId}`,
    { signal, params: { page, size: 30, newestFirst: true } }, true)
}

export function sendMessage(receiverId: string, content: string) {
  const data = new URLSearchParams({ receiverId, content })
  return request('/messages', { method: 'POST', data }, true)
}

export async function fetchUnreadCount(signal?: AbortSignal) {
  const { count } = await requestData<{ count: number }>('/messages/unread-count', { signal }, true)
  return Number(count) || 0
}

export function subscribeToMessageUpdates(signal: AbortSignal, onUpdate: (event: string) => void) {
  return subscribeToUpdates('/messages/updates', signal, onUpdate)
}

export function markConversationRead(peerId: string, through: string) {
  return requestData<{ updated: number }>(`/messages/conversation/${peerId}/read`,
    { method: 'PUT', params: { through } }, true)
}

export const feedPageSize = 10

export async function fetchFeed(page: number, signal: AbortSignal): Promise<Page<FeedItem>> {
  const result = await requestData<Page<FeedItem>>('/feed', { signal, params: { page, size: feedPageSize } }, true)
  return { ...result, records: result.records.map(item => ({ ...item, reader: normalizeReader(item.reader) })) }
}

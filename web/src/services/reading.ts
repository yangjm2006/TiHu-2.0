import { demoMode } from '../demo/mode'
import { demoAccount, readDemoProfile } from '../demo/account'
import type { Favorite, Page, ReadingStatus, Review, ReviewVote, ShelfCounts } from '../models/reading'
import { request, requestData } from './request'

export const readingPageSize = 10

function demoPage<T>(records: T[], page: number): Page<T> {
  return {
    records: records.slice((page - 1) * readingPageSize, page * readingPageSize),
    total: records.length,
    pages: Math.ceil(records.length / readingPageSize),
  }
}

export async function getBookActivity(bookId: string, signal: AbortSignal) {
  if (demoMode) {
    const data = (await import('../demo/reading')).readDemo()
    const status = data.favorites.includes(bookId) ? data.statuses[bookId] ?? 'WANT' : null
    return { score: data.scores[bookId] ?? null, status }
  }
  const params = { bookId }
  const [{ score }, { collected, status }] = await Promise.all([
    requestData<{ score: number | null }>('/ratings/my', { signal, params }, true),
    requestData<{ collected: boolean; status?: ReadingStatus | null }>('/collections/check', { signal, params }, true),
  ])
  return { score, status: collected ? status ?? 'WANT' : null }
}

export async function submitRating(bookId: string, score: number) {
  if (demoMode) {
    const { changeDemo } = await import('../demo/reading')
    changeDemo(data => { data.scores[bookId] = score })
    return
  }
  await request('/ratings', { method: 'POST', params: { bookId, score } }, true)
}

/** 放入书架并设置阅读状态；status 为 null 时取消收藏。 */
export async function setReadingStatus(bookId: string, status: ReadingStatus | null) {
  if (demoMode) {
    const { changeDemo, localNow } = await import('../demo/reading')
    changeDemo(data => {
      if (status !== 'READ') delete data.readAt[bookId]
      else if (data.statuses[bookId] !== 'READ') data.readAt[bookId] = localNow()
      if (!status) {
        data.favorites = data.favorites.filter(id => id !== bookId)
        delete data.statuses[bookId]
        return
      }
      if (!data.favorites.includes(bookId)) data.favorites.unshift(bookId)
      data.statuses[bookId] = status
    })
    return
  }
  if (status) await request('/collections', { method: 'POST', params: { bookId, status } }, true)
  else await request('/collections', { method: 'DELETE', params: { bookId } }, true)
}

export async function fetchFavorites(status: ReadingStatus | null, page: number, signal: AbortSignal): Promise<Page<Favorite>> {
  if (demoMode) return demoPage((await import('../demo/reading')).demoFavorites(status), page)
  const params: Record<string, string | number> = { page, size: readingPageSize }
  if (status) params.status = status
  const result = await requestData<Page<Favorite & { bookInfo?: { cover?: string | null } | null }>>(
    '/collections', { signal, params }, true)
  return {
    ...result,
    records: result.records.map(({ bookInfo, ...item }) => ({
      ...item,
      bookId: String(item.bookId),
      cover: item.cover ?? bookInfo?.cover ?? null,
      status: item.status ?? 'WANT',
    })),
  }
}

export async function fetchShelfCounts(signal: AbortSignal): Promise<ShelfCounts> {
  if (demoMode) {
    const counts: ShelfCounts = { WANT: 0, READING: 0, READ: 0 }
    for (const book of (await import('../demo/reading')).demoFavorites(null)) counts[book.status]++
    return counts
  }
  return requestData<ShelfCounts>('/collections/counts', { signal }, true)
}

export async function fetchReviews(bookId: string | null, page: number, signal: AbortSignal) {
  if (demoMode) return demoPage((await import('../demo/reading')).readDemo().reviews.filter(item => !bookId || item.bookId === bookId), page)
  const path = bookId ? `/comments/book/${bookId}` : '/comments/admin'
  const result = await requestData<Page<Review>>(path, { signal, params: { page, size: readingPageSize } }, true)
  return {
    ...result,
    records: result.records.map(item => ({
      ...item,
      id: String(item.id),
      userId: String(item.userId),
      bookId: String(item.bookId),
      parentId: item.parentId == null ? null : String(item.parentId),
      myVote: item.myVote ?? 0,
    })),
  }
}

export async function publishReview(bookId: string, content: string, parentCommentId?: string) {
  if (demoMode) {
    const { changeDemo } = await import('../demo/reading')
    changeDemo(data => data.reviews.push({
      id: String(data.nextReview++), bookId, content, parentId: parentCommentId ?? null,
      userId: demoAccount.id, username: readDemoProfile().username,
      likeCount: 0, dislikeCount: 0, myVote: 0,
    }))
    return
  }
  const data = new URLSearchParams({ bookId, content })
  if (parentCommentId) data.set('parentCommentId', parentCommentId)
  await request('/comments', { method: 'POST', data }, true)
}

export async function setReviewVote(id: string, vote: ReviewVote) {
  if (demoMode) {
    const { changeDemo } = await import('../demo/reading')
    changeDemo(data => {
      const review = data.reviews.find(item => item.id === id)
      if (!review) return
      review.likeCount += Number(vote === 1) - Number(review.myVote === 1)
      review.dislikeCount += Number(vote === -1) - Number(review.myVote === -1)
      review.myVote = vote
    })
    return
  }
  const action = vote === -1 ? 'dislike' : 'like'
  await request(`/comments/${id}/${action}`, { method: vote === 0 ? 'DELETE' : 'POST' }, true)
}

export async function removeReview(id: string, asAdmin = false) {
  if (demoMode) {
    const { changeDemo } = await import('../demo/reading')
    changeDemo(data => {
      const removed = new Set([id, ...data.reviews.filter(item => item.parentId === id).map(item => item.id)])
      data.reviews = data.reviews.filter(item => !removed.has(item.id))
    })
    return
  }
  await request(asAdmin ? `/comments/admin/${id}` : `/comments/${id}`, { method: 'DELETE' }, true)
}

export async function editReview(id: string, content: string) {
  if (demoMode) {
    const { changeDemo } = await import('../demo/reading')
    changeDemo(data => {
      const review = data.reviews.find(item => item.id === id && item.userId === demoAccount.id)
      if (!review) throw new Error('书评不存在。')
      review.content = content
    })
    return
  }
  await request(`/comments/${id}`, { method: 'PUT', data: { content } }, true)
}

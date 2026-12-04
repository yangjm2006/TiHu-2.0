import type { ReadingStatus, Review } from '../models/reading'
import { demoCatalog } from './catalog'

interface ReadingData {
  scores: Record<string, number>
  favorites: string[]
  statuses: Record<string, ReadingStatus>
  /** 标记为「读过」的时间，书湖按它分年份。 */
  readAt: Record<string, string>
  reviews: Review[]
  nextReview: number
}

const key = 'tihu.demo.reading'
export function readDemo(): ReadingData {
  const saved = sessionStorage.getItem(key)
  if (!saved) return { scores: {}, favorites: [], statuses: {}, readAt: {}, reviews: [], nextReview: 1 }

  const { votes, ...data }: ReadingData & { votes?: string[] } = JSON.parse(saved)
  return {
    ...data,
    statuses: data.statuses ?? {},
    readAt: data.readAt ?? {},
    reviews: data.reviews.map(review => ({
      ...review,
      dislikeCount: review.dislikeCount ?? 0,
      myVote: review.myVote ?? (votes?.includes(review.id) ? 1 : 0),
    })),
  }
}

export function changeDemo(change: (data: ReadingData) => void) {
  const data = readDemo()
  change(data)
  sessionStorage.setItem(key, JSON.stringify(data))
}

export function demoFavorites(status: ReadingStatus | null) {
  const { favorites, statuses } = readDemo()
  return favorites.flatMap(bookId => {
    const book = demoCatalog.find(item => item.id === bookId)
    const bookStatus = statuses[bookId] ?? 'WANT'
    if (!book || (status && bookStatus !== status)) return []
    return [{ bookId, title: book.title, author: book.author, cover: book.cover, status: bookStatus }]
  })
}

/** 本地时间的 ISO 字符串，精确到秒。 */
export function localNow() {
  const now = new Date()
  return new Date(now.getTime() - now.getTimezoneOffset() * 60_000).toISOString().slice(0, 19)
}

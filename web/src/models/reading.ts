export interface Page<T> {
  records: T[]
  total: number
  pages: number
}

export type ReviewVote = -1 | 0 | 1

export interface Review {
  id: string
  bookId: string
  userId: string
  parentId: string | null
  username: string | null
  bookTitle?: string | null
  content: string
  likeCount: number
  dislikeCount: number
  myVote: ReviewVote
}

export type ReadingStatus = 'WANT' | 'READING' | 'READ'

export const readingStatusLabels: Record<ReadingStatus, string> = {
  WANT: '想读',
  READING: '在读',
  READ: '读过',
}

export const readingStatuses = Object.keys(readingStatusLabels) as ReadingStatus[]

export interface Favorite {
  bookId: string
  title: string
  author?: string | null
  cover?: string | null
  status: ReadingStatus
}

export type ShelfCounts = Record<ReadingStatus, number>

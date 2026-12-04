export interface Book {
  id: string
  title: string
  author?: string | null
  description?: string | null
  cover?: string | null
  isbn?: string | null
  publishDate?: string | null
  averageScore?: number | null
  ratingCount?: number | null
  tags?: string[] | null
}

export interface BookDetail {
  bookInfo: Book
  favoriteCount: number
  ratings: {
    avgScore: number | null
    ratingCount: number
    distribution: Record<string, number>
  }
}

export interface BookPage {
  records: Book[]
  total: number
  pages: number
}

export const sortOptions = {
  default: '默认排序',
  rating_desc: '评分最高',
  title_asc: '书名排序',
} as const

export type SortOrder = keyof typeof sortOptions
export interface CatalogTag {
  name: string
  bookCount: number
}

export interface BookFilters {
  keyword: string
  tag: string
  sort: SortOrder
  page: number
}

export const pageSize = 8

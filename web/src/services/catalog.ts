import { pageSize, type Book, type BookDetail, type BookFilters, type BookPage, type CatalogTag } from '../models/catalog'
import { demoMode } from '../demo/mode'
import { request, requestData } from './request'

function normalizeBook(book: Omit<Book, 'id'> & { id: number | string }): Book {
  return { ...book, id: String(book.id) }
}

export async function fetchShowcase(signal: AbortSignal): Promise<Book[]> {
  if (demoMode) {
    const { demoCatalog } = await import('../demo/catalog')
    return demoCatalog.slice(0, 3)
  }
  return requestData<Book[]>('/books/showcase', { signal })
}

export async function fetchBooks(filters: BookFilters, signal: AbortSignal): Promise<BookPage> {
  if (demoMode) {
    const { demoBooks } = await import('../demo/catalog')
    return demoBooks(filters)
  }

  const params = new URLSearchParams({
    page: String(filters.page),
    size: String(pageSize),
    sort: filters.sort,
  })
  if (filters.keyword) params.set('keyword', filters.keyword)
  if (filters.tag) params.set('tags', filters.tag)

  const page = await requestData<BookPage>('/books', { signal, params })
  return { ...page, records: page.records.map(normalizeBook) }
}

/** 同标签里评分较高的几本书，用于详情页「相似好书」。 */
export async function fetchSimilarBooks(book: Book, signal: AbortSignal, limit = 4): Promise<Book[]> {
  const found = new Map<string, Book>()
  for (const tag of (book.tags ?? []).slice(0, 3)) {
    const page = await fetchBooks({ keyword: '', tag, sort: 'rating_desc', page: 1 }, signal)
    for (const candidate of page.records) {
      if (candidate.id !== book.id && !found.has(candidate.id)) found.set(candidate.id, candidate)
    }
    if (found.size >= limit) break
  }
  return [...found.values()].slice(0, limit)
}

export async function fetchTags(signal: AbortSignal): Promise<string[]> {
  if (demoMode) return (await import('../demo/catalog')).demoTags
  const tags = await requestData<{ name: string }[]>('/tags', { signal })
  return tags.map(tag => tag.name)
}

export async function fetchCatalogTags(signal: AbortSignal): Promise<CatalogTag[]> {
  if (demoMode) {
    const { demoCatalog, demoTags } = await import('../demo/catalog')
    return demoTags.map(name => ({ name, bookCount: demoCatalog.filter(book => book.tags?.includes(name)).length }))
  }
  return requestData<CatalogTag[]>('/tags', { params: { withCounts: true }, signal })
}

export async function fetchBook(id: string, signal: AbortSignal): Promise<BookDetail> {
  if (demoMode) {
    const [{ demoDetail, demoRatingAverage }, { readDemo }] = await Promise.all([import('../demo/catalog'), import('../demo/reading')])
    const detail = demoDetail(id)
    const activity = readDemo()
    if (activity.favorites.includes(id)) detail.favoriteCount++
    const score = activity.scores[id]
    if (score != null) {
      const { ratings } = detail
      ratings.ratingCount++
      ratings.avgScore = demoRatingAverage(detail.bookInfo, score)
      ratings.distribution[score] = (ratings.distribution[score] ?? 0) + 1
    }
    return detail
  }
  const detail = await requestData<BookDetail>(`/books/${encodeURIComponent(id)}`, { signal })
  return { ...detail, bookInfo: normalizeBook(detail.bookInfo) }
}

export interface BookInput {
  title: string
  author: string
  isbn: string
  description: string
  cover: string
  tags: string[]
}

export function saveBook(input: BookInput, id?: string) {
  return request(id ? `/books/${id}` : '/books', { method: id ? 'PUT' : 'POST', data: input }, true)
}

export function archiveBook(id: string) {
  return request(`/books/${id}`, { method: 'DELETE' }, true)
}

export function createTag(name: string) {
  return request('/tags', { method: 'POST', data: { name } }, true)
}

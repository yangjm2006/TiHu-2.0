import { bookListPageSize, type BookList, type BookListPage, type NewBookList } from '../models/book-list'
import { demoMode } from '../demo/mode'
import { request, requestData } from './request'

const endpoint = '/book-lists'

function normalizeList(list: BookList): BookList {
  return {
    ...list,
    id: String(list.id),
    userId: String(list.userId),
    bookInfos: list.bookInfos.map(book => ({ ...book, id: String(book.id) })),
  }
}

export async function fetchBookLists(page: number, signal: AbortSignal): Promise<BookListPage> {
  if (demoMode) return (await import('../demo/book-lists')).listDemoBookLists(page)
  const result = await requestData<BookListPage>(endpoint, { signal, params: { page, size: bookListPageSize } }, true)
  return { ...result, records: result.records.map(normalizeList) }
}

export async function fetchBookList(id: string, signal: AbortSignal): Promise<BookList> {
  if (demoMode) return (await import('../demo/book-lists')).getDemoBookList(id)
  return normalizeList(await requestData<BookList>(`${endpoint}/${id}`, { signal }, true))
}

export async function createBookList(input: NewBookList, initialBookId?: string): Promise<BookList> {
  if (demoMode) return (await import('../demo/book-lists')).createDemoBookList(input, initialBookId)
  const { bookList } = await requestData<{ bookList: BookList }>(
    endpoint, {
      method: 'POST',
      data: new URLSearchParams({
        title: input.title,
        description: input.description,
        publicVisible: String(input.publicVisible),
        ...(initialBookId ? { initialBookId } : {}),
      }),
    }, true,
  )
  return normalizeList(bookList)
}

export async function setBookListVisibility(id: string, publicVisible: boolean) {
  if (demoMode) return (await import('../demo/book-lists')).setDemoVisibility(id, publicVisible)
  await request(`${endpoint}/${id}/visibility`, { method: 'PUT', params: { publicVisible } }, true)
}

export async function addBookToList(id: string, bookId: string) {
  if (demoMode) return (await import('../demo/book-lists')).addDemoBook(id, bookId)
  await request(`${endpoint}/${id}/books`, { method: 'POST', params: { bookId } }, true)
}

export async function removeBookFromList(id: string, bookId: string) {
  if (demoMode) return (await import('../demo/book-lists')).removeDemoBook(id, bookId)
  await request(`${endpoint}/${id}/books`, { method: 'DELETE', params: { bookId } }, true)
}

export async function deleteBookList(id: string) {
  if (demoMode) return (await import('../demo/book-lists')).deleteDemoBookList(id)
  await request(`${endpoint}/${id}`, { method: 'DELETE' }, true)
}

export async function fetchMyBookLists(page: number, signal: AbortSignal): Promise<BookListPage> {
  if (demoMode) return (await import('../demo/book-lists')).listDemoBookLists(page, 'mine')
  const result = await requestData<BookListPage>(`${endpoint}/mine`, { signal, params: { page, size: bookListPageSize } }, true)
  return { ...result, records: result.records.map(normalizeList) }
}

export async function fetchPublicBookLists(page: number, signal: AbortSignal): Promise<BookListPage> {
  if (demoMode) return (await import('../demo/book-lists')).listDemoBookLists(page, 'public')
  const result = await requestData<BookListPage>(`${endpoint}/public`, { signal, params: { page, size: bookListPageSize } })
  return { ...result, records: result.records.map(normalizeList) }
}

export async function fetchPublicBookList(id: string, signal: AbortSignal): Promise<BookList> {
  if (demoMode) {
    const list = (await import('../demo/book-lists')).getDemoBookList(id)
    if (!list.publicVisible) throw new Error('书单不存在。')
    return list
  }
  return normalizeList(await requestData<BookList>(`${endpoint}/public/${id}`, { signal }))
}

/** 按 bookIds 的先后保存书单内图书顺序。 */
export async function reorderBookList(id: string, bookIds: string[]) {
  if (demoMode) return (await import('../demo/book-lists')).reorderDemoBooks(id, bookIds)
  await request(`${endpoint}/${id}/books/order`, { method: 'PUT', data: { bookIds } }, true)
}

export async function editBookList(id: string, title: string, description: string) {
  if (demoMode) return (await import('../demo/book-lists')).editDemoBookList(id, title, description)
  await request(`${endpoint}/${id}`, { method: 'PUT', data: { title, description } }, true)
}

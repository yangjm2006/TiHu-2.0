import { bookListPageSize, type BookList, type BookListPage, type NewBookList } from '../models/book-list'
import { demoAccount, readDemoProfile } from './account'
import { demoCatalog } from './catalog'

const storageKey = 'tihu.demo.book-lists'
const library = {
  id: '1',
  userId: '2',
  owner: '图书馆',
  title: '周末阅读',
  description: '从几本风格不同的小说里选一本。',
  publicVisible: true,
  bookCount: 3,
  bookInfos: demoCatalog.slice(0, 3).map(({ id, title, author }) => ({ id, title, author })),
} satisfies BookList

function lists(): BookList[] {
  const saved = sessionStorage.getItem(storageKey)
  return saved ? JSON.parse(saved) as BookList[] : [library]
}

function save(next: BookList[]) {
  sessionStorage.setItem(storageKey, JSON.stringify(next))
}

export function demoBookListStats() {
  let publicCount = 0
  let largest = 0
  for (const list of lists()) {
    if (list.userId !== demoAccount.id) continue
    if (list.publicVisible) publicCount++
    largest = Math.max(largest, list.bookCount)
  }
  return { publicCount, largest }
}

export function listDemoBookLists(page: number, scope: 'public' | 'mine' | 'visible' = 'visible'): BookListPage {
  const all = lists().filter(list => {
    if (scope === 'mine') return list.userId === demoAccount.id
    if (scope === 'public') return list.publicVisible
    return list.publicVisible || list.userId === demoAccount.id
  })
  return {
    records: all.slice((page - 1) * bookListPageSize, page * bookListPageSize),
    pages: Math.ceil(all.length / bookListPageSize),
    total: all.length,
  }
}

function requireList(all: BookList[], id: string) {
  const list = all.find(item => item.id === id)
  if (!list) throw new Error('书单不存在。')
  return list
}

export function getDemoBookList(id: string) {
  return requireList(lists(), id)
}

export function createDemoBookList(input: NewBookList, initialBookId?: string) {
  const all = lists()
  const book = demoCatalog.find(item => item.id === initialBookId)
  if (initialBookId && !book) throw new Error('图书不存在。')
  const bookInfos = book ? [{ id: book.id, title: book.title, author: book.author }] : []
  // Demo IDs only need to be unique within this tab.
  const id = String(Math.max(0, ...all.map(item => Number(item.id))) + 1)
  const list = { ...input, id, userId: demoAccount.id, owner: readDemoProfile().username, bookCount: bookInfos.length, bookInfos }
  save([list, ...all])
  return list
}

function updateList(id: string, update: (list: BookList, all: BookList[]) => BookList[]) {
  const all = lists()
  const list = requireList(all, id)
  if (list.userId !== demoAccount.id) throw new Error('只能修改自己的书单。')
  save(update(list, all))
}

export function setDemoVisibility(id: string, publicVisible: boolean) {
  updateList(id, (list, all) => {
    list.publicVisible = publicVisible
    return all
  })
}

export function addDemoBook(id: string, bookId: string) {
  updateList(id, (list, all) => {
    const book = demoCatalog.find(item => item.id === bookId)
    if (!book) throw new Error('图书不存在。')
    if (!list.bookInfos.some(item => item.id === bookId)) {
      const { id, title, author } = book
      list.bookInfos.push({ id, title, author })
      list.bookCount = list.bookInfos.length
    }
    return all
  })
}

export function removeDemoBook(id: string, bookId: string) {
  updateList(id, (list, all) => {
    list.bookInfos = list.bookInfos.filter(book => book.id !== bookId)
    list.bookCount = list.bookInfos.length
    return all
  })
}

export function reorderDemoBooks(id: string, bookIds: string[]) {
  updateList(id, (list, all) => {
    const byId = new Map(list.bookInfos.map(book => [book.id, book]))
    list.bookInfos = bookIds.flatMap(bookId => byId.get(bookId) ?? [])
    list.bookCount = list.bookInfos.length
    return all
  })
}

export function deleteDemoBookList(id: string) {
  updateList(id, (_list, all) => all.filter(item => item.id !== id))
}

export function editDemoBookList(id: string, title: string, description: string) {
  updateList(id, (list, all) => {
    list.title = title
    list.description = description
    return all
  })
}

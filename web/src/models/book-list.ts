export interface ListedBook {
  id: string
  title: string
  author?: string | null
}

export interface BookList {
  id: string
  userId: string
  owner?: string | null
  title: string
  description?: string | null
  publicVisible: boolean
  bookCount: number
  bookInfos: ListedBook[]
}

export interface BookListPage {
  records: BookList[]
  pages: number
  total: number
}

export interface NewBookList {
  title: string
  description: string
  publicVisible: boolean
}

export const bookListPageSize = 8

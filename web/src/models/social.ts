export interface Reader {
  id: string
  username: string
  avatar?: string | null
}

export interface ReaderProfile {
  reader: Reader
  bio?: string | null
  followingCount: number
  followerCount: number
  following: boolean
  reviews: { id: string; bookId: string; bookTitle: string; content: string }[]
  bookLists: { id: string; title: string }[]
}

export type ConnectionKind = 'followees' | 'followers'

export interface Conversation {
  peerId: string
  peerUser: Reader | null
  lastMessage: string
  lastTime: string | null
  unreadCount?: number
}

export type FeedType = 'REVIEW' | 'BOOK_LIST' | 'SHELF'

export interface FeedItem {
  id: string
  type: FeedType
  time: string | null
  reader: Reader
  bookId: string | null
  bookTitle: string | null
  bookCover: string | null
  content: string | null
  listId: string | null
  listTitle: string | null
  status: 'WANT' | 'READING' | 'READ' | null
}

export interface ChatMessage {
  id: string
  senderId: string
  content: string
  createdAt: string | null
}

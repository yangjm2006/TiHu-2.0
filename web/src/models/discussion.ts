export interface DiscussionAuthor {
  id: string
  username: string
}

export interface DiscussionLike {
  likes: number
  liked: boolean
}

export interface DiscussionPostInput {
  title: string
  content: string
}

export interface DiscussionPost extends DiscussionPostInput, DiscussionLike {
  id: string
  author: DiscussionAuthor | null
  createTime: string
  editTime: string | null
  comments: number
}

export interface DiscussionComment extends DiscussionLike {
  id: string
  author: DiscussionAuthor | null
  content: string | null
  createTime: string
  editTime: string | null
  parentId: string | null
  replyTo: string | null
  deleted: boolean
  replies: number
}

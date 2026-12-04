import type { DiscussionComment, DiscussionLike, DiscussionPost, DiscussionPostInput } from '../models/discussion'
import type { Page } from '../models/reading'
import { request, requestData } from './request'

const posts = '/discussion/posts'
const comments = (postId: string) => `${posts}/${postId}/comments`

export function fetchDiscussionPosts(page: number, signal: AbortSignal) {
  return requestData<Page<DiscussionPost>>(posts, { signal, params: { page } }, true)
}

export function fetchDiscussionPost(id: string, signal: AbortSignal) {
  return requestData<DiscussionPost>(`${posts}/${id}`, { signal }, true)
}

export function saveDiscussionPost(input: DiscussionPostInput) {
  return requestData<{ id: string }>(posts, { method: 'POST', data: input }, true)
}

export function editDiscussionPost(id: string, input: DiscussionPostInput) {
  return requestData<DiscussionPost>(`${posts}/${id}`, { method: 'PUT', data: input }, true)
}

export function removeDiscussionPost(id: string) {
  return request(`${posts}/${id}`, { method: 'DELETE' }, true)
}

export function setDiscussionPostLike(id: string, liked: boolean) {
  return requestData<DiscussionLike>(`${posts}/${id}/like`, { method: 'PUT', data: { liked } }, true)
}

export function fetchDiscussionComments(postId: string, page: number, signal: AbortSignal) {
  return requestData<Page<DiscussionComment>>(comments(postId), { signal, params: { page } }, true)
}

export function fetchDiscussionReplies(postId: string, rootId: string, page: number, signal: AbortSignal) {
  return requestData<Page<DiscussionComment>>(`${comments(postId)}/${rootId}/replies`, { signal, params: { page } }, true)
}

export function publishDiscussionComment(postId: string, content: string, parentId?: string) {
  return request(comments(postId), { method: 'POST', data: { content, parentId } }, true)
}

export function editDiscussionComment(postId: string, id: string, content: string) {
  return request(`${comments(postId)}/${id}`, { method: 'PUT', data: { content } }, true)
}

export function removeDiscussionComment(postId: string, id: string) {
  return request(`${comments(postId)}/${id}`, { method: 'DELETE' }, true)
}

export function setDiscussionCommentLike(postId: string, id: string, liked: boolean) {
  return requestData<DiscussionLike>(`${comments(postId)}/${id}/like`, { method: 'PUT', data: { liked } }, true)
}

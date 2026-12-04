<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import DiscussionByline from '../components/DiscussionByline.vue'
import DiscussionPostForm from '../components/DiscussionPostForm.vue'
import DiscussionThread from '../components/DiscussionThread.vue'
import PageControls from '../components/PageControls.vue'
import { usePage } from '../composables/usePage'
import type { DiscussionPost, DiscussionPostInput } from '../models/discussion'
import {
  editDiscussionPost, fetchDiscussionComments, fetchDiscussionPost, publishDiscussionComment, removeDiscussionPost,
  setDiscussionPostLike,
} from '../services/discussion'
import { requestError } from '../services/request'
import { useSession } from '../stores/session'

const router = useRouter()
const route = useRoute()
const session = useSession()
const id = computed(() => String(route.params.id ?? ''))
const query = computed(() => ({ id: id.value, viewer: session.user?.id }))
const post = ref<DiscussionPost>()
const loading = ref(true)
const error = ref('')
const retry = ref(0)
const commentSection = ref<HTMLElement>()
const editing = ref(false)
const draft = ref('')
const pending = ref(false)
const actionError = ref('')
const commentError = ref('')
const ownPost = computed(() => !!session.user && post.value?.author?.id === session.user.id)
const loginLink = computed(() => ({ name: 'login', query: { next: route.fullPath } }))
const {
  page, data: comments, loading: loadingComments, error: commentsError, reload: reloadComments, reloadInBackground,
} = usePage(query, ({ id }, page, signal) =>
  id ? fetchDiscussionComments(id, page, signal) : Promise.resolve({ records: [], total: 0, pages: 0 }),
)

watch(id, () => {
  editing.value = false
  draft.value = ''
  actionError.value = ''
  commentError.value = ''
})

watch([query, retry], async ([current], _, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  loading.value = true
  error.value = ''
  post.value = undefined
  if (!current.id) return
  try {
    const loaded = await fetchDiscussionPost(current.id, controller.signal)
    if (!controller.signal.aborted) post.value = loaded
  } catch (cause) {
    if (!controller.signal.aborted) error.value = requestError(cause)
  } finally {
    if (!controller.signal.aborted) loading.value = false
  }
}, { immediate: true })

async function perform(work: (postId: string) => Promise<void>, errorTarget = actionError) {
  if (!post.value || pending.value) return
  const postId = post.value.id
  pending.value = true
  errorTarget.value = ''
  try { await work(postId) }
  catch (cause) {
    if (id.value === postId) errorTarget.value = requestError(cause)
  } finally { pending.value = false }
}

function edit(open: boolean) {
  editing.value = open
  actionError.value = ''
}

function save(input: DiscussionPostInput) {
  void perform(async postId => {
    const updated = await editDiscussionPost(postId, input)
    if (post.value?.id !== postId) return
    Object.assign(post.value, { title: updated.title, content: updated.content, editTime: updated.editTime })
    edit(false)
  })
}

function like() {
  if (!post.value) return
  const target = !post.value.liked
  void perform(async postId => {
    const reaction = await setDiscussionPostLike(postId, target)
    if (post.value?.id === postId) Object.assign(post.value, reaction)
  })
}

function remove() {
  if (!confirm('删除这篇帖子及其讨论？')) return
  void perform(async postId => {
    await removeDiscussionPost(postId)
    if (id.value === postId) await router.replace({ name: 'discussion' })
  })
}

function commentsChanged(countChange: number) {
  if (post.value) post.value.comments = Math.max(0, post.value.comments + countChange)
  reloadInBackground()
}

function comment() {
  const content = draft.value.trim()
  if (!content) return
  void perform(async postId => {
    await publishDiscussionComment(postId, content)
    if (post.value?.id !== postId) return
    draft.value = ''
    commentsChanged(1)
    page.value = 1
  }, commentError)
}

function showComments() {
  commentSection.value?.focus({ preventScroll: true })
  commentSection.value?.scrollIntoView()
}
</script>

<template>
  <section class="shell list-page discussion-page">
    <RouterLink class="discussion-back" :to="{ name: 'discussion' }"><span aria-hidden="true">←</span> 返回讨论区</RouterLink>
    <p v-if="loading" class="state-panel" role="status">正在打开帖子…</p>
    <div v-else-if="error" class="state-panel">
      <p role="alert">{{ error }}</p>
      <button type="button" class="secondary-button" @click="retry++">重新加载</button>
    </div>
    <template v-else-if="post">
      <article class="discussion-card discussion-post">
        <h1>{{ post.title }}</h1>
        <DiscussionByline :author="post.author" :create-time="post.createTime" :edit-time="post.editTime" />
        <p class="discussion-text">{{ post.content }}</p>
        <div v-if="!editing" class="inline-actions discussion-post-actions">
          <button v-if="session.user" type="button" class="secondary-button discussion-like"
            :aria-pressed="post.liked" :disabled="pending" @click="like">{{ post.liked ? '已点赞' : '点赞' }} {{ post.likes }}</button>
          <span v-else class="muted">{{ post.likes }} 个赞</span>
          <button type="button" class="text-button" @click="showComments">
            {{ post.comments }} 条评论
          </button>
          <button v-if="ownPost" type="button" class="text-button" :disabled="pending" @click="edit(true)">编辑帖子</button>
          <button v-if="ownPost || session.user?.role === 'ADMIN'" type="button" class="text-button"
            :disabled="pending" @click="remove">删除帖子</button>
        </div>
        <p v-if="actionError && !editing" class="form-error" role="alert">{{ actionError }}</p>
        <DiscussionPostForm v-if="editing && ownPost" :initial="post" :pending="pending" :error="actionError"
          @save="save" @cancel="edit(false)" />
      </article>

      <section ref="commentSection" v-keep-height="loadingComments" class="discussion-comments" aria-labelledby="discussion-comments-heading" tabindex="-1">
        <div class="discussion-list-heading">
          <h2 id="discussion-comments-heading">评论区</h2>
        </div>
        <form v-if="session.user" class="form-panel discussion-form" @submit.prevent="comment">
          <label class="form-field">
            <span>写下你的评论</span>
            <textarea v-model="draft" rows="3" maxlength="1000" required :disabled="pending" />
          </label>
          <p v-if="commentError" class="form-error" role="alert">{{ commentError }}</p>
          <div><button class="primary-button" :disabled="pending || !draft.trim()">发表评论</button></div>
        </form>
        <div v-else-if="!session.restoring" class="discussion-sign-in">
          <RouterLink class="secondary-button" :to="loginLink">登录参与讨论</RouterLink>
        </div>
        <p v-if="loadingComments" class="state-panel" role="status">正在加载评论…</p>
        <div v-else-if="commentsError" class="state-panel">
          <p role="alert">{{ commentsError }}</p>
          <button type="button" class="secondary-button" @click="reloadComments">重新加载</button>
        </div>
        <p v-else-if="!comments?.records.length" class="state-panel">还没有评论。</p>
        <template v-else>
          <ul class="discussion-list">
            <DiscussionThread v-for="item in comments.records" :key="item.id" :post-id="post.id"
              :comment="item" @changed="commentsChanged" />
          </ul>
          <PageControls v-model="page" :pages="comments.pages" label="评论分页" />
        </template>
      </section>
    </template>
  </section>
</template>

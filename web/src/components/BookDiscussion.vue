<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import PageControls from './PageControls.vue'
import { usePage } from '../composables/usePage'
import { demoMode } from '../demo/mode'
import { readMilestone } from '../models/pelican'
import { readingStatuses, readingStatusLabels, type ReadingStatus, type Review, type ReviewVote } from '../models/reading'
import { readingPageSize, editReview, fetchReviews, getBookActivity, publishReview, removeReview, setReadingStatus, setReviewVote, submitRating } from '../services/reading'
import { badgeNewsText, newBadgeNames } from '../services/badge'
import { fetchPelican } from '../services/pelican'
import { requestError } from '../services/request'
import { useSession } from '../stores/session'

const props = defineProps<{ bookId: string }>()
const emit = defineEmits<{ activityChanged: [] }>()
const session = useSession()
const { page, data, loading, error, reload } = usePage(() => props.bookId, fetchReviews)
const score = ref<number | null>(null)
const status = ref<ReadingStatus | null>(null)
/** 刚标记为「读过」时提示书湖里多了一条鱼。 */
const justRead = ref(false)
/** 读完这本后鹈鹕伙伴长大或解锁了配饰。 */
const pelicanNews = ref('')
const badgeNews = ref('')
const activityReady = ref(false)
const activityError = ref('')
const activityRevision = ref(0)
const pending = ref(false)
const actionError = ref('')
const content = ref('')
const replying = ref<Review>()
const editing = ref<Review>()
const editedContent = ref('')
const knownReviews = computed(() => new Map(data.value?.records.map(review => [review.id, review])))

watch([() => props.bookId, () => session.user?.id, activityRevision], async ([id, user], _, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  activityReady.value = false
  activityError.value = ''
  score.value = null
  status.value = null
  if (!user) return
  try {
    const result = await getBookActivity(id, controller.signal)
    if (!controller.signal.aborted) {
      score.value = result.score
      status.value = result.status
      activityReady.value = true
    }
  } catch (cause) {
    if (!controller.signal.aborted) activityError.value = requestError(cause)
  }
}, { immediate: true })

async function perform(action: () => Promise<void>) {
  if (pending.value) return
  pending.value = true
  actionError.value = ''
  try { await action() } catch (cause) { actionError.value = requestError(cause) } finally { pending.value = false }
}

function saveScore() {
  const value = score.value
  if (value == null || !Number.isInteger(value) || value < 1 || value > 10) return
  void perform(async () => {
    await submitRating(props.bookId, value)
    emit('activityChanged')
  })
}

function changeStatus(next: ReadingStatus | null) {
  if (next === status.value) return
  void perform(async () => {
    await setReadingStatus(props.bookId, next)
    justRead.value = next === 'READ' && status.value !== 'READ'
    status.value = next
    pelicanNews.value = ''
    badgeNews.value = ''
    emit('activityChanged')
    const user = session.user?.id
    if (justRead.value && user) {
      // 鹈鹕伙伴的消息只是锦上添花，读不到就不提
      void fetchPelican(user).then(pelican => {
        if (justRead.value) pelicanNews.value = readMilestone(pelican.stats) ?? ''
      }).catch(() => undefined)
      void newBadgeNames(user).then(names => {
        if (justRead.value) badgeNews.value = badgeNewsText(names)
      })
    }
  })
}

function post() {
  const text = content.value.trim()
  if (!text) return
  void perform(async () => {
    await publishReview(props.bookId, text, replying.value?.id)
    content.value = ''
    replying.value = undefined
    // The old endpoint orders comments from oldest to newest.
    const lastPage = Math.ceil(((data.value?.total ?? 0) + 1) / readingPageSize)
    if (page.value !== lastPage) page.value = lastPage
    else reload()
  })
}

function beginEdit(review: Review) {
  editing.value = review
  editedContent.value = review.content
}

function updateReview() {
  const id = editing.value?.id
  const text = editedContent.value.trim()
  if (!id || !text) return
  void perform(async () => {
    await editReview(id, text)
    editing.value = undefined
    reload()
  })
}

function voteOnReview(review: Review, direction: Exclude<ReviewVote, 0>) {
  const target = review.myVote === direction ? 0 : direction
  void perform(async () => {
    await setReviewVote(review.id, target)
    reload()
  })
}

function remove(id: string) {
  if (confirm('撤回这条书评？')) void perform(async () => {
    await removeReview(id)
    if (replying.value?.id === id) replying.value = undefined
    reload()
  })
}
</script>

<template>
  <section v-keep-height="loading" class="reading-panel" aria-labelledby="reviews-heading">
    <h2 id="reviews-heading">读者书评</h2>
    <p v-if="activityError" class="form-error" role="alert">{{ activityError }}
      <button class="text-button" @click="activityRevision++">重试</button>
    </p>
    <div v-if="activityReady" class="inline-actions reading-actions">
      <form class="inline-actions" @submit.prevent="saveScore">
        <label for="my-score">我的评分</label>
        <select id="my-score" v-model="score" :disabled="pending">
          <option :value="null" disabled>选择分数</option>
          <option v-for="value in 10" :key="value" :value="value">{{ value }} 分</option>
        </select>
        <button class="secondary-button" :disabled="pending || score == null">保存评分</button>
      </form>
      <div class="shelf-status" role="group" aria-labelledby="shelf-status-label">
        <span id="shelf-status-label">{{ status ? '已收藏' : '收藏为' }}</span>
        <button v-for="option in readingStatuses" :key="option" type="button" class="secondary-button"
          :aria-pressed="status === option" :disabled="pending" @click="changeStatus(option)">
          {{ readingStatusLabels[option] }}
        </button>
        <button v-if="status" type="button" class="text-button" :disabled="pending" @click="changeStatus(null)">取消收藏</button>
      </div>
      <p v-if="justRead" class="lake-new-fish" role="status">
        湖里多了一条小鱼。<RouterLink :to="{ name: 'book-lake' }">去我的书湖看看 <span aria-hidden="true">→</span></RouterLink>
      </p>
      <p v-if="justRead && pelicanNews" class="lake-new-fish pelican-news" role="status">
        {{ pelicanNews }}<RouterLink :to="demoMode || !session.user ? { name: 'account' } : { name: 'reader', params: { id: session.user.id } }">去看看它 <span aria-hidden="true">→</span></RouterLink>
      </p>
      <p v-if="justRead && badgeNews" class="lake-new-fish badge-news" role="status">
        {{ badgeNews }}<RouterLink :to="demoMode || !session.user ? { name: 'account' } : { name: 'reader', params: { id: session.user.id } }">去徽章墙看看 <span aria-hidden="true">→</span></RouterLink>
      </p>
    </div>

    <form class="form-panel review-form" @submit.prevent="post">
      <label class="form-field">
        <span>{{ replying ? `回复 ${replying.username || '读者'}` : '写下你的读后感' }}</span>
        <textarea v-model="content" rows="3" maxlength="200" required :disabled="pending" />
      </label>
      <div class="inline-actions">
        <button class="primary-button" :disabled="pending || !content.trim()">发布</button>
        <button v-if="replying" type="button" class="text-button" @click="replying = undefined">取消回复</button>
      </div>
    </form>
    <form v-if="editing" class="form-panel review-form" @submit.prevent="updateReview">
      <label class="form-field">编辑书评<textarea v-model="editedContent" rows="3" maxlength="200" required :disabled="pending" /></label>
      <div class="inline-actions">
        <button class="primary-button" :disabled="pending || !editedContent.trim()">保存编辑</button>
        <button type="button" class="text-button" :disabled="pending" @click="editing = undefined">取消</button>
      </div>
    </form>
    <p v-if="actionError" class="form-error" role="alert">{{ actionError }}</p>
    <p v-if="loading" class="state-panel" role="status">书评正在浮上来…</p>
    <div v-else-if="error" class="state-panel">
      <p role="alert">{{ error }}</p>
      <button class="secondary-button" @click="reload">重试</button>
    </div>
    <p v-else-if="!data?.records.length" class="state-panel">湖面还很平静，来写第一条书评吧。</p>
    <template v-else>
      <ul class="review-list">
        <li v-for="review in data.records" :key="review.id" :class="{ reply: review.parentId }">
          <RouterLink v-if="!demoMode && review.username" class="review-author"
            :to="{ name: 'reader', params: { id: review.userId } }">{{ review.username }}</RouterLink>
          <strong v-else>{{ review.username || '读者' }}</strong>
          <span v-if="review.parentId" class="muted"> · 回复{{ knownReviews.get(review.parentId)?.username || '书评' }}</span>
          <p class="description">{{ review.content }}</p>
          <div class="inline-actions">
            <button type="button" class="secondary-button review-vote"
              :aria-pressed="review.myVote === 1" :disabled="pending" @click="voteOnReview(review, 1)">
              点赞 {{ review.likeCount }}
            </button>
            <button type="button" class="secondary-button review-vote"
              :aria-pressed="review.myVote === -1" :disabled="pending" @click="voteOnReview(review, -1)">
              点踩 {{ review.dislikeCount }}
            </button>
            <button v-if="!review.parentId" class="text-button" :disabled="pending" @click="replying = review">回复</button>
            <template v-if="review.userId === session.user?.id">
              <button class="text-button" :disabled="pending" @click="beginEdit(review)">编辑</button>
              <button class="text-button" :disabled="pending" @click="remove(review.id)">撤回</button>
            </template>
          </div>
        </li>
      </ul>
      <PageControls v-model="page" :pages="data.pages" label="书评分页" />
    </template>
  </section>
</template>

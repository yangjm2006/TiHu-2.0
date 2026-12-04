<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import BookDiscussion from '../components/BookDiscussion.vue'
import { useSession } from '../stores/session'
import BookCover from '../components/BookCover.vue'
import type { Book, BookDetail } from '../models/catalog'
import { fetchBook, fetchSimilarBooks } from '../services/catalog'
import { requestError } from '../services/request'

const route = useRoute()
const router = useRouter()
const session = useSession()
const canGoBack = computed(() => {
  const { back, current } = router.options.history.state
  return current === route.fullPath && typeof back === 'string' && back.startsWith('/') && !back.startsWith('//')
})
const detail = ref<BookDetail>()
const errorMessage = ref('')
const loading = ref(true)
const retry = ref(0)
const refresh = ref(0)
const refreshError = ref('')
const similar = ref<Book[]>([])
const distribution = computed(() => Array.from({ length: 10 }, (_, index) => {
  const score = 10 - index
  return { score, count: detail.value?.ratings.distribution[String(score)] ?? 0 }
}))

watch([() => route.params.id, retry, refresh] as const, async ([id, attempt], previous, onCleanup) => {
  if (typeof id !== 'string') return
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  const background = id === previous?.[0] && attempt === previous?.[1] && !!detail.value
  if (!background) {
    detail.value = undefined
    loading.value = true
    errorMessage.value = ''
  }
  refreshError.value = ''

  try {
    const result = await fetchBook(id, controller.signal)
    if (!controller.signal.aborted) detail.value = result
  } catch (error) {
    if (!controller.signal.aborted) {
      if (background) refreshError.value = requestError(error)
      else errorMessage.value = requestError(error)
    }
  } finally {
    if (!controller.signal.aborted) loading.value = false
  }
}, { immediate: true })

// 只在换书时加载；评分和收藏刷新统计时不重复请求。
watch(() => detail.value?.bookInfo.id, async (id, _, onCleanup) => {
  similar.value = []
  const book = detail.value?.bookInfo
  if (!id || !book?.tags?.length) return
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  try {
    const books = await fetchSimilarBooks(book, controller.signal)
    if (!controller.signal.aborted) similar.value = books
  } catch {
    // 相似推荐是附加内容，加载失败时整块不显示。
  }
})
</script>

<template>
  <section class="shell detail">
    <button v-if="canGoBack" class="back-link" type="button" @click="router.back()">← 返回上一页</button>
    <RouterLink v-else class="back-link" :to="{ name: 'catalog', query: route.query }">← 返回图书广场</RouterLink>

    <div v-if="loading" class="state-panel" role="status">正在翻开这本书…</div>
    <div v-else-if="errorMessage" class="state-panel">
      <p role="alert">{{ errorMessage }}</p>
      <button type="button" class="secondary-button" @click="retry++">重新加载</button>
    </div>
    <template v-else-if="detail">
      <article class="detail-summary">
        <BookCover :book="detail.bookInfo" eager />
        <div>
          <h1>{{ detail.bookInfo.title }}</h1>
          <p class="detail-author">{{ detail.bookInfo.author || '作者未录入' }}</p>
          <div v-if="detail.bookInfo.tags?.length" class="filters">
            <RouterLink
              v-for="tag in detail.bookInfo.tags"
              :key="tag"
              :to="{ name: 'catalog', query: { tag } }"
            >{{ tag }}</RouterLink>
          </div>
          <dl class="detail-metadata">
            <div v-if="detail.bookInfo.isbn"><dt>ISBN</dt><dd>{{ detail.bookInfo.isbn }}</dd></div>
            <div v-if="detail.bookInfo.publishDate"><dt>出版日期</dt><dd>{{ detail.bookInfo.publishDate.slice(0, 10) }}</dd></div>
            <div><dt>收藏人数</dt><dd>{{ detail.favoriteCount }}</dd></div>
          </dl>
          <div class="inline-actions detail-actions">
            <RouterLink class="secondary-button add-to-list" :to="{ name: 'book-lists', query: { book: detail.bookInfo.id } }">
              加入书单
            </RouterLink>
            <RouterLink class="secondary-button add-to-bottle" :to="{ name: 'bottles', query: { book: detail.bookInfo.id } }">
              <svg viewBox="0 0 20 40" aria-hidden="true"><path d="M8 2 H12 V8 L15 13 V35 Q15 38 12 38 H8 Q5 38 5 35 V13 L8 8 Z" /></svg>装进漂流瓶
            </RouterLink>
          </div>
          <h2>内容简介</h2>
          <p class="description">{{ detail.bookInfo.description || '这本书还没有简介。' }}</p>
        </div>
      </article>

      <section class="rating-panel" aria-labelledby="rating-title">
        <div>
          <h2 id="rating-title">读者评分</h2>
          <p v-if="detail.ratings.ratingCount && detail.ratings.avgScore != null" class="detail-score">
            {{ detail.ratings.avgScore.toFixed(1) }} <small>/ 10</small>
          </p>
          <p class="muted">{{ detail.ratings.ratingCount ? `${detail.ratings.ratingCount} 人评分` : '还没有人评分' }}</p>
        </div>
        <ul v-if="detail.ratings.ratingCount" class="rating-distribution" aria-label="评分分布">
          <li v-for="row in distribution" :key="row.score">
            <span>{{ row.score }} 分</span>
            <progress :max="detail.ratings.ratingCount" :value="row.count" :aria-label="`${row.score} 分，${row.count} 人`" />
            <span>{{ row.count }} 人</span>
          </li>
        </ul>
      </section>
      <p v-if="refreshError" class="form-error" role="alert">
        无法刷新统计。<button class="text-button" @click="refresh++">重试</button>
      </p>
      <BookDiscussion v-if="session.user" :key="detail.bookInfo.id" :book-id="detail.bookInfo.id" @activity-changed="refresh++" />
      <section v-else class="reading-panel">
        <h2>读者书评</h2>
        <p class="muted lead">湖边的读者在这里交换读后感。</p>
        <RouterLink class="back-link" :to="{ name: 'login', query: { next: route.fullPath } }">登录后查看书评、评分和收藏</RouterLink>
      </section>
      <section v-if="similar.length" class="similar-books" aria-labelledby="similar-title">
        <div class="section-heading">
          <h2 id="similar-title">同一片水域的好书</h2>
          <p class="muted">与《{{ detail.bookInfo.title }}》同标签、评分较高的书</p>
        </div>
        <ul class="book-grid similar-grid">
          <li v-for="book in similar" :key="book.id">
            <RouterLink class="book-card" :to="{ name: 'book', params: { id: book.id }, query: route.query }">
              <BookCover :book="book" />
              <div class="book-card-body">
                <h3>{{ book.title }}</h3>
                <p class="muted">{{ book.author || '作者未录入' }}</p>
                <p v-if="book.ratingCount && book.averageScore != null" class="score">{{ book.averageScore.toFixed(1) }} 分</p>
                <p v-else class="muted">暂无评分</p>
              </div>
            </RouterLink>
          </li>
        </ul>
      </section>
    </template>
  </section>
</template>

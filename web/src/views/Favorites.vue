<script setup lang="ts">
import { computed, ref, shallowRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import BookCover from '../components/BookCover.vue'
import PageControls from '../components/PageControls.vue'
import { usePage } from '../composables/usePage'
import { readingStatuses, readingStatusLabels, type ReadingStatus, type ShelfCounts } from '../models/reading'
import { fetchFavorites, fetchShelfCounts, setReadingStatus } from '../services/reading'
import { requestError } from '../services/request'

const route = useRoute()
const router = useRouter()
const status = computed<ReadingStatus | null>(() => {
  const value = route.query.status
  return typeof value === 'string' && (readingStatuses as string[]).includes(value) ? value as ReadingStatus : null
})
const { page, data, loading, error, reload } = usePage(status, fetchFavorites)
const counts = shallowRef<ShelfCounts>()
const countsRevision = ref(0)
const total = computed(() => counts.value ? readingStatuses.reduce((sum, key) => sum + counts.value![key], 0) : undefined)
const pending = ref(false)
const actionError = ref('')
const feedback = ref('')

watch(countsRevision, async (_, __, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  try {
    const result = await fetchShelfCounts(controller.signal)
    if (!controller.signal.aborted) counts.value = result
  } catch {
    // 数量只用于标签，读取失败时仍可浏览书架。
  }
}, { immediate: true })

function showStatus(next: ReadingStatus | null) {
  void router.replace({ query: { ...route.query, status: next ?? undefined } })
}

function selectStatus(event: Event, book: { bookId: string; status: ReadingStatus; title: string }) {
  const select = event.target as HTMLSelectElement
  const next = select.value as ReadingStatus
  // Keep the displayed state consistent with the shelf until the write succeeds.
  select.value = book.status
  void change(book.bookId, next, book.title)
}

async function change(bookId: string, next: ReadingStatus | null, title: string) {
  if (pending.value) return
  if (!next && !confirm(`把《${title}》移出收藏？`)) return
  pending.value = true
  actionError.value = ''
  feedback.value = ''
  try {
    await setReadingStatus(bookId, next)
    feedback.value = next ? `《${title}》已标记为「${readingStatusLabels[next]}」。` : `《${title}》已移出收藏。`
    reload()
    countsRevision.value++
  } catch (cause) {
    actionError.value = requestError(cause)
  } finally {
    pending.value = false
  }
}

const emptyCopy: Record<ReadingStatus | 'ALL', string> = {
  ALL: '喉囊还空着。在图书详情选「想读」「在读」或「读过」，书就会收进这里。',
  WANT: '还没有想读的书。去图书广场撒一网吧。',
  READING: '眼下没有在读的书。从「想读」里挑一本开始吧。',
  READ: '还没有读完的书。读完一本后，在详情里标记「读过」。',
}
</script>

<template>
  <section v-keep-height="loading" class="shell list-page">
    <p class="eyebrow">鹈鹕的喉囊</p>
    <h1>我的收藏</h1>
    <p class="muted lead">按阅读进度分成想读、在读和读过，读到哪儿一眼就能看到。读过的书会变成小鱼，游进<RouterLink class="inline-link" :to="{ name: 'book-lake' }">我的书湖</RouterLink>。</p>

    <div class="filters shelf-tabs" role="group" aria-label="按阅读状态筛选">
      <button type="button" :aria-pressed="!status" @click="showStatus(null)">
        全部<span v-if="total != null" class="tab-count">{{ total }}</span>
      </button>
      <button v-for="option in readingStatuses" :key="option" type="button"
        :aria-pressed="status === option" @click="showStatus(option)">
        {{ readingStatusLabels[option] }}<span v-if="counts" class="tab-count">{{ counts[option] }}</span>
      </button>
    </div>

    <p v-if="feedback" class="feedback" role="status">{{ feedback }}</p>
    <p v-if="actionError" class="form-error" role="alert">{{ actionError }}</p>
    <p v-if="loading" class="state-panel" role="status">正在翻看书架…</p>
    <div v-else-if="error" class="state-panel">
      <p role="alert">{{ error }}</p>
      <button class="secondary-button" @click="reload">重试</button>
    </div>
    <div v-else-if="!data?.records.length" class="state-panel">
      <p>{{ emptyCopy[status ?? 'ALL'] }}</p>
      <RouterLink class="back-link" :to="{ name: 'catalog' }">去图书广场找书</RouterLink>
    </div>
    <template v-else>
      <ul class="shelf-list">
        <li v-for="book in data.records" :key="book.bookId" class="shelf-item">
          <RouterLink class="shelf-cover" :to="{ name: 'book', params: { id: book.bookId } }" tabindex="-1" aria-hidden="true">
            <BookCover :book="{ id: book.bookId, title: book.title, cover: book.cover }" />
          </RouterLink>
          <div class="shelf-copy">
            <RouterLink :to="{ name: 'book', params: { id: book.bookId } }">{{ book.title }}</RouterLink>
            <p v-if="book.author" class="muted">{{ book.author }}</p>
            <span class="status-chip" :data-status="book.status">{{ readingStatusLabels[book.status] }}</span>
          </div>
          <div class="shelf-actions">
            <label class="sr-only" :for="`status-${book.bookId}`">《{{ book.title }}》的阅读状态</label>
            <select :id="`status-${book.bookId}`" :value="book.status" :disabled="pending"
              @change="selectStatus($event, book)">
              <option v-for="option in readingStatuses" :key="option" :value="option">{{ readingStatusLabels[option] }}</option>
            </select>
            <button class="text-button" :disabled="pending" @click="change(book.bookId, null, book.title)">取消收藏</button>
          </div>
        </li>
      </ul>
      <PageControls v-model="page" :pages="data.pages" />
    </template>
  </section>
</template>

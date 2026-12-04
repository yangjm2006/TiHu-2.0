<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { demoMode } from '../demo/mode'
import type { BookList } from '../models/book-list'
import { deleteBookList, editBookList, fetchBookList, fetchPublicBookList, removeBookFromList, reorderBookList, setBookListVisibility } from '../services/book-lists'
import { requestError } from '../services/request'
import { useSession } from '../stores/session'

const route = useRoute()
const router = useRouter()
const session = useSession()
const id = computed(() => String(route.params.id ?? ''))
const list = ref<BookList>()
const publicOnly = computed(() => route.name === 'public-book-list')
const backLink = computed(() => ({
  name: publicOnly.value ? 'public-book-lists' : 'book-lists',
  query: {
    scope: !publicOnly.value && route.query.scope === 'mine' ? 'mine' : undefined,
    page: typeof route.query.page === 'string' && /^[1-9]\d*$/.test(route.query.page) ? route.query.page : undefined,
  },
}))
const owned = computed(() => !publicOnly.value && !!list.value && list.value.userId === session.user?.id)
const loading = ref(true)
const retry = ref(0)
const loadError = ref('')
const actionError = ref('')
const pending = ref(false)
const editing = ref<{ title: string; description: string }>()

watch([id, publicOnly, retry], async ([activeId, publicScope], _, onCleanup) => {
  if (!activeId) return
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  loading.value = true
  list.value = undefined
  editing.value = undefined
  loadError.value = ''
  actionError.value = ''
  try {
    const load = publicScope ? fetchPublicBookList : fetchBookList
    const data = await load(activeId, controller.signal)
    if (!controller.signal.aborted) list.value = data
  } catch (error) {
    if (!controller.signal.aborted) loadError.value = requestError(error)
  } finally {
    if (!controller.signal.aborted) loading.value = false
  }
}, { immediate: true })

async function mutate(action: (list: BookList) => Promise<void>, deleted = false) {
  const activeList = list.value
  if (!activeList || !owned.value || pending.value) return
  pending.value = true
  actionError.value = ''
  try {
    await action(activeList)
    if (id.value !== activeList.id || route.name !== 'book-list') return
    if (deleted) await router.replace(backLink.value)
    else retry.value++
  } catch (error) {
    if (id.value === activeList.id) actionError.value = requestError(error)
  } finally {
    pending.value = false
  }
}

function editDetails() {
  if (list.value) {
    editing.value = { title: list.value.title, description: list.value.description ?? '' }
  }
}

function saveDetails() {
  const title = editing.value?.title.trim()
  const description = editing.value?.description.trim() ?? ''
  if (!title) {
    actionError.value = '请输入书单标题。'
    return
  }
  void mutate(active => editBookList(active.id, title, description))
}

function changeVisibility() {
  void mutate(active => setBookListVisibility(active.id, !active.publicVisible))
}

function removeBook(bookId: string, title: string) {
  if (confirm(`从书单移除《${title}》？`)) {
    void mutate(active => removeBookFromList(active.id, bookId))
  }
}

// 先在页面上换位，保存失败再换回来，避免每次移动都整页重新加载。
async function moveBook(index: number, offset: -1 | 1) {
  const active = list.value
  const target = index + offset
  if (!active || !owned.value || pending.value || target < 0 || target >= active.bookInfos.length) return
  const previous = active.bookInfos
  const next = previous.slice()
  ;[next[index], next[target]] = [next[target], next[index]]
  list.value = { ...active, bookInfos: next }
  pending.value = true
  actionError.value = ''
  try {
    await reorderBookList(active.id, next.map(book => book.id))
  } catch (error) {
    if (list.value?.id === active.id) {
      list.value = { ...list.value, bookInfos: previous }
      actionError.value = requestError(error)
    }
  } finally {
    pending.value = false
  }
}

function removeList() {
  if (list.value && confirm(`删除书单「${list.value.title}」？`)) {
    void mutate(active => deleteBookList(active.id), true)
  }
}
</script>

<template>
  <section class="shell list-page">
    <RouterLink class="back-link" :to="backLink">← {{ publicOnly ? '返回公开书单' : backLink.query.scope ? '返回我的书单' : '返回全部可见书单' }}</RouterLink>
    <div v-if="loading" class="state-panel" role="status">正在打开书单…</div>
    <div v-else-if="loadError" class="state-panel">
      <p role="alert">{{ loadError }}</p>
      <button type="button" class="secondary-button" @click="retry++">重新加载</button>
    </div>
    <template v-else-if="list">
      <div class="section-heading">
        <h1>{{ list.title }}</h1>
        <div v-if="owned" class="inline-actions">
          <button type="button" class="secondary-button" :disabled="pending" @click="editDetails">编辑书单</button>
          <button type="button" class="secondary-button" :disabled="pending" @click="changeVisibility">
            {{ list.publicVisible ? '设为私密' : '公开书单' }}
          </button>
          <button type="button" class="danger-button" :disabled="pending" @click="removeList">删除书单</button>
        </div>
      </div>
      <p class="muted">
        <RouterLink v-if="!demoMode && list.owner" class="review-author"
          :to="{ name: 'reader', params: { id: list.userId } }">{{ list.owner }}</RouterLink>
        <template v-else>{{ list.owner || '读者书单' }}</template>
        · {{ list.publicVisible ? '公开' : '私密' }} · {{ list.bookCount }} 本
      </p>
      <p v-if="list.description" class="description list-description">{{ list.description }}</p>
      <form v-if="editing" class="form-panel list-form" @submit.prevent="saveDetails">
        <label class="form-field">书单标题<input v-model="editing.title" maxlength="100" required :disabled="pending" /></label>
        <label class="form-field">书单简介<textarea v-model="editing.description" maxlength="2000" rows="3" :disabled="pending" /></label>
        <div class="inline-actions">
          <button class="primary-button" :disabled="pending">保存</button>
          <button type="button" class="text-button" :disabled="pending" @click="editing = undefined">取消</button>
        </div>
      </form>
      <p v-if="actionError" class="form-error" role="alert">{{ actionError }}</p>
      <p v-if="owned && list.bookInfos.length > 1" class="muted list-order-hint">用「上移」「下移」调整顺序，排在前面的书会先被看到。</p>
      <ol v-if="list.bookInfos.length" class="list-books" :class="{ 'list-books-ordered': owned }">
        <li v-for="(book, index) in list.bookInfos" :key="book.id">
          <span class="list-position" aria-hidden="true">{{ index + 1 }}</span>
          <div>
            <RouterLink :to="{ name: 'book', params: { id: book.id } }">{{ book.title }}</RouterLink>
            <p v-if="book.author" class="muted">{{ book.author }}</p>
          </div>
          <div v-if="owned" class="inline-actions list-item-actions">
            <button type="button" class="text-button" :disabled="pending || index === 0"
              :aria-label="`上移《${book.title}》`" @click="moveBook(index, -1)">上移</button>
            <button type="button" class="text-button" :disabled="pending || index === list.bookInfos.length - 1"
              :aria-label="`下移《${book.title}》`" @click="moveBook(index, 1)">下移</button>
            <button type="button" class="text-button" :disabled="pending" @click="removeBook(book.id, book.title)">移除</button>
          </div>
        </li>
      </ol>
      <div v-else class="state-panel">
        <p>书单还空着，去湖里捞几本吧。</p>
        <RouterLink v-if="owned" class="back-link" :to="{ name: 'catalog' }">去图书广场找书</RouterLink>
      </div>
    </template>
  </section>
</template>

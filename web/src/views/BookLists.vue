<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import PageControls from '../components/PageControls.vue'
import type { BookListPage, NewBookList } from '../models/book-list'
import { addBookToList, createBookList, fetchBookLists, fetchMyBookLists, fetchPublicBookLists } from '../services/book-lists'
import { requestError } from '../services/request'
import { useSession } from '../stores/session'

const route = useRoute()
const router = useRouter()
const session = useSession()
const page = computed(() => {
  const value = typeof route.query.page === 'string' && /^\d+$/.test(route.query.page) ? Number(route.query.page) : 1
  return value > 0 && value <= 2_147_483_647 ? value : 1
})
const publicOnly = computed(() => route.name === 'public-book-lists')
const selectedBook = computed(() => {
  const value = route.query.book
  return !publicOnly.value && typeof value === 'string' && /^[1-9]\d{0,18}$/.test(value) ? value : ''
})
const mine = computed(() => !publicOnly.value && (route.query.scope === 'mine' || !!selectedBook.value))
const result = ref<BookListPage>()
const loading = ref(true)
const retry = ref(0)
const errorMessage = ref('')
const actionError = ref('')
const pending = ref(false)
const showForm = ref(false)
const titleInput = ref<HTMLInputElement>()
const input = ref<NewBookList>({ title: '', description: '', publicVisible: false })

watch([page, mine, publicOnly, retry], async ([activePage, ownedOnly, publicScope], _, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  loading.value = true
  errorMessage.value = ''
  try {
    const load = publicScope ? fetchPublicBookLists : ownedOnly ? fetchMyBookLists : fetchBookLists
    const data = await load(activePage, controller.signal)
    if (controller.signal.aborted) return
    const lastPage = Math.max(1, data.pages)
    if (activePage > lastPage) {
      await router.replace(pageLink(lastPage))
    } else {
      result.value = data
    }
  } catch (error) {
    if (!controller.signal.aborted) errorMessage.value = requestError(error)
  } finally {
    if (!controller.signal.aborted) loading.value = false
  }
}, { immediate: true })

function pageLink(nextPage: number) {
  return { name: publicOnly.value ? 'public-book-lists' : 'book-lists', query: { ...route.query, page: nextPage > 1 ? String(nextPage) : undefined } }
}

function detailLink(id: string) {
  return {
    name: publicOnly.value ? 'public-book-list' : 'book-list',
    params: { id },
    query: { scope: mine.value ? 'mine' : undefined, page: page.value > 1 ? String(page.value) : undefined },
  }
}

async function toggleForm() {
  showForm.value = !showForm.value
  if (showForm.value) {
    await nextTick()
    titleInput.value?.focus()
  }
}

async function save() {
  const title = input.value.title.trim()
  if (!title) {
    actionError.value = '请输入书单标题。'
    return
  }
  const origin = route.fullPath
  await submit(async () => {
    const list = await createBookList({ ...input.value, title, description: input.value.description.trim() }, selectedBook.value || undefined)
    if (route.fullPath !== origin) return
    await router.push({ name: 'book-list', params: { id: list.id }, query: { scope: 'mine' } })
  })
}

async function add(id: string) {
  const bookId = selectedBook.value
  if (!bookId) return
  await submit(async () => {
    await addBookToList(id, bookId)
    if (route.name === 'book-lists' && selectedBook.value === bookId) {
      await router.push(detailLink(id))
    }
  })
}

async function submit(action: () => Promise<void>) {
  if (pending.value) return
  pending.value = true
  actionError.value = ''
  try {
    await action()
  } catch (error) {
    actionError.value = requestError(error)
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <section v-keep-height="loading" class="shell list-page">
    <div class="section-heading">
      <h1>{{ publicOnly ? '公开书单' : mine ? '我的书单' : '图书书单' }}</h1>
      <button v-if="!publicOnly" type="button" class="primary-button" :disabled="pending" :aria-expanded="showForm" @click="toggleForm">
        {{ showForm ? '收起表单' : '新建书单' }}
      </button>
    </div>
    <nav v-if="!selectedBook" class="filters" aria-label="书单视图">
      <RouterLink :to="{ name: 'public-book-lists' }">公开书单</RouterLink>
      <RouterLink v-if="session.user" :to="{ name: 'book-lists' }" exact-active-class=""
        :class="{ 'router-link-exact-active': !publicOnly && !mine }" :aria-current-value="mine ? 'false' : 'page'">全部可见书单</RouterLink>
      <RouterLink :to="{ name: 'book-lists', query: { scope: 'mine' } }" exact-active-class=""
        :class="{ 'router-link-exact-active': mine }" :aria-current-value="mine ? 'page' : 'false'">我的书单</RouterLink>
    </nav>
    <p v-if="selectedBook" class="selection-notice">
      选择一个书单，或新建书单并加入这本书。
      <RouterLink :to="{ name: 'book', params: { id: selectedBook } }">返回图书详情</RouterLink>
    </p>

    <form v-if="showForm && !publicOnly" class="form-panel list-form" @submit.prevent="save">
      <label class="form-field">
        <span>书单标题</span>
        <input ref="titleInput" v-model="input.title" maxlength="100" required :disabled="pending" />
      </label>
      <label class="form-field">
        <span>简介（可选）</span>
        <textarea v-model="input.description" rows="3" maxlength="2000" :disabled="pending" />
      </label>
      <label class="checkbox-field">
        <input v-model="input.publicVisible" type="checkbox" :disabled="pending" />
        公开书单
      </label>
      <button type="submit" class="secondary-button" :disabled="pending">{{ selectedBook ? '创建并加入图书' : '创建书单' }}</button>
    </form>
    <p v-if="actionError" class="form-error" role="alert">{{ actionError }}</p>

    <div v-if="loading" class="state-panel" role="status">正在打开书单…</div>
    <div v-else-if="errorMessage" class="state-panel">
      <p role="alert">{{ errorMessage }}</p>
      <button type="button" class="secondary-button" @click="retry++">重新加载</button>
    </div>
    <div v-else-if="!result?.records.length" class="state-panel">
      <p>{{ publicOnly ? '暂时没有公开书单。' : mine ? '你还没有创建书单。' : '暂时没有可浏览的书单。' }}</p>
      <button v-if="!publicOnly && !showForm" type="button" class="secondary-button" @click="toggleForm">创建第一个书单</button>
      <RouterLink v-else-if="publicOnly" class="back-link" :to="{ name: 'catalog' }">去图书广场找书</RouterLink>
    </div>
    <template v-else>
      <p class="collection-count muted">共 {{ result.total }} 个书单</p>
      <ul class="list-grid">
        <li v-for="list in result.records" :key="list.id" class="list-card">
          <RouterLink :to="detailLink(list.id)">
            <h2>{{ list.title }}</h2>
          </RouterLink>
          <p class="muted">
            {{ list.userId === session.user?.id ? '我的书单' : list.owner || '读者书单' }}
            · {{ list.publicVisible ? '公开' : '私密' }} · {{ list.bookCount }} 本
          </p>
          <p v-if="list.description" class="description">{{ list.description }}</p>
          <template v-if="selectedBook && list.userId === session.user?.id">
            <span v-if="list.bookInfos.some(book => book.id === selectedBook)" class="muted">已在此书单</span>
            <button v-else type="button" class="secondary-button" :disabled="pending" @click="add(list.id)">添加到此书单</button>
          </template>
        </li>
      </ul>
      <PageControls :model-value="page" :pages="result.pages" :page-link="pageLink" label="书单分页" />
    </template>
  </section>
</template>

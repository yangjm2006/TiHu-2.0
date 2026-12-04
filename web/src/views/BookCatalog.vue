<script setup lang="ts">
import LakeScene from '../components/LakeScene.vue'
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import BookCover from '../components/BookCover.vue'
import PageControls from '../components/PageControls.vue'
import TagCloud from '../components/TagCloud.vue'
import { sortOptions, type BookFilters, type BookPage, type CatalogTag, type SortOrder } from '../models/catalog'
import { fetchBooks, fetchCatalogTags } from '../services/catalog'
import { requestError } from '../services/request'

const route = useRoute()
const router = useRouter()
const filters = computed<BookFilters>(() => {
  const { keyword, tag, sort, page } = route.query
  const parsedPage = typeof page === 'string' && /^\d+$/.test(page) ? Number(page) : 1
  return {
    keyword: typeof keyword === 'string' ? keyword.trim() : '',
    tag: typeof tag === 'string' ? tag.trim() : '',
    sort: sort === 'rating_desc' || sort === 'title_asc' ? sort : 'default',
    page: parsedPage > 0 && parsedPage <= 2_147_483_647 ? parsedPage : 1,
  }
})

const searchText = ref('')
const tags = ref<CatalogTag[]>([])
const tagError = ref('')
const tagsLoading = ref(false)
const catalog = ref<BookPage>()
const loading = ref(true)
const errorMessage = ref('')
const retry = ref(0)
const tagController = new AbortController()

watch(() => filters.value.keyword, keyword => { searchText.value = keyword }, { immediate: true })
watch([filters, retry], async ([active], _, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  loading.value = true
  errorMessage.value = ''

  try {
    const result = await fetchBooks(active, controller.signal)
    if (controller.signal.aborted) return
    const lastPage = Math.max(result.pages, 1)
    if (active.page > lastPage) {
      await updateFilters({ page: lastPage }, true)
    } else {
      catalog.value = result
    }
  } catch (error) {
    if (!controller.signal.aborted) errorMessage.value = requestError(error)
  } finally {
    if (!controller.signal.aborted) loading.value = false
  }
}, { immediate: true })

async function loadTags() {
  tagsLoading.value = true
  tagError.value = ''
  try {
    tags.value = await fetchCatalogTags(tagController.signal)
  } catch (error) {
    if (!tagController.signal.aborted) tagError.value = requestError(error)
  } finally {
    if (!tagController.signal.aborted) tagsLoading.value = false
  }
}

onMounted(loadTags)
onUnmounted(() => tagController.abort())

function filtersLink(changes: Partial<BookFilters>) {
  const next = { ...filters.value, page: 1, ...changes }
  return {
    name: 'catalog',
    query: {
      keyword: next.keyword || undefined,
      tag: next.tag || undefined,
      sort: next.sort === 'default' ? undefined : next.sort,
      page: next.page === 1 ? undefined : String(next.page),
    },
  }
}

function pageLink(page: number) {
  return filtersLink({ page })
}

function updateFilters(changes: Partial<BookFilters>, replace = false) {
  const location = filtersLink(changes)
  return replace ? router.replace(location) : router.push(location)
}

function search() {
  searchText.value = searchText.value.trim()
  void updateFilters({ keyword: searchText.value })
}

function changeSort(event: Event) {
  void updateFilters({ sort: (event.target as HTMLSelectElement).value as SortOrder })
}
</script>

<template>
  <section class="hero">
    <div class="shell hero-inner">
      <p class="eyebrow">湖面上的每一本书</p>
      <h1>图书广场</h1>
      <p>搜索书名或作者，也可以用标签缩小范围。</p>
      <form class="search-form" role="search" @submit.prevent="search">
        <label class="sr-only" for="book-search">搜索书名或作者</label>
        <input id="book-search" v-model="searchText" type="search" placeholder="书名或作者，比如白夜行、东野圭吾" />
        <button class="primary-button" type="submit">搜索</button>
      </form>
    </div>
    <LakeScene compact />
  </section>

  <section class="shell catalog" aria-labelledby="catalog-heading">
    <div class="catalog-controls">
      <div>
        <h2 id="catalog-heading">{{ filters.keyword || filters.tag ? '筛选结果' : '全部图书' }}</h2>
        <p v-if="!errorMessage && catalog" class="muted" role="status">
          <template v-if="loading">正在更新结果…</template>
          <template v-else>
            <span v-if="filters.keyword">“{{ filters.keyword }}” · </span>
            <span v-if="filters.tag">{{ filters.tag }} · </span>共 {{ catalog.total }} 本
          </template>
        </p>
      </div>
      <div class="sort-control">
        <RouterLink v-if="filters.keyword || filters.tag" class="text-button"
          :to="filtersLink({ keyword: '', tag: '' })">清除筛选</RouterLink>
        <label for="book-sort">排序</label>
        <select id="book-sort" :value="filters.sort" @change="changeSort">
          <option v-for="(label, value) in sortOptions" :key="value" :value="value">{{ label }}</option>
        </select>
      </div>
    </div>

    <TagCloud
      v-if="tags.length || filters.tag"
      :tags="tags"
      :active-tag="filters.tag"
      @select="tag => updateFilters({ tag })"
    />
    <p v-if="tagError" class="tag-error" role="status">
      标签没能加载出来。<button type="button" class="text-button" :disabled="tagsLoading" @click="loadTags">重试</button>
    </p>

    <div v-if="loading && !catalog" class="state-panel" role="status">鹈鹕正在捞书…</div>
    <div v-else-if="errorMessage" class="state-panel">
      <p role="alert">{{ errorMessage }}</p>
      <button type="button" class="secondary-button" @click="retry++">重新加载</button>
    </div>
    <div v-else-if="!catalog?.records.length" class="state-panel">
      <p>{{ filters.keyword || filters.tag ? '没有找到符合条件的图书。试试只搜书名中的几个字，或放宽标签筛选。' : '图书广场暂时还没有上架的图书。' }}</p>
    </div>
    <template v-else>
      <ul class="book-grid" :aria-busy="loading" :inert="loading">
        <li v-for="(book, index) in catalog.records" :key="book.id">
          <RouterLink class="book-card" :to="{ name: 'book', params: { id: book.id }, query: route.query }">
            <BookCover :book="book" :eager="index < 4" />
            <div class="book-card-body">
              <h3>{{ book.title }}</h3>
              <p class="muted">{{ book.author || '作者未录入' }}</p>
              <p v-if="book.ratingCount && book.averageScore != null" class="score">{{ book.averageScore.toFixed(1) }} 分</p>
              <p v-else class="muted">暂无评分</p>
            </div>
          </RouterLink>
        </li>
      </ul>

      <PageControls :model-value="filters.page" :pages="catalog.pages" :page-link="pageLink" label="图书分页" />
    </template>
  </section>
</template>

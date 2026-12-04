<script setup lang="ts">
import LakeScene from '../components/LakeScene.vue'
import PelicanCatch from '../components/PelicanCatch.vue'
import SkyBadge from '../components/SkyBadge.vue'
import { ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import BookCover from '../components/BookCover.vue'
import type { Book } from '../models/catalog'
import { fetchShowcase } from '../services/catalog'

const router = useRouter()
const searchText = ref('')
const books = ref<Book[]>([])
const loading = ref(true)
const failed = ref(false)
const retry = ref(0)

watch(retry, async (_, __, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  loading.value = true
  failed.value = false
  try {
    const result = await fetchShowcase(controller.signal)
    if (!controller.signal.aborted) books.value = result
  } catch {
    if (!controller.signal.aborted) failed.value = true
  } finally {
    if (!controller.signal.aborted) loading.value = false
  }
}, { immediate: true })

function search() {
  const keyword = searchText.value.trim()
  void router.push({ name: 'catalog', query: { keyword: keyword || undefined } })
}
</script>

<template>
  <section class="hero home-hero">
    <div class="shell home-layout">
      <div class="home-copy">
        <p class="eyebrow">湖畔共享书房</p>
        <h1><span>TiHu 鹈鹕</span>湖边捞一本好书</h1>
        <p>像鹈鹕守在水边等鱼那样，慢慢挑一本想读的书。读完写下感想，再把好书收进书单，分给同一片湖边的读者。</p>
        <form class="search-form" role="search" @submit.prevent="search">
          <label class="sr-only" for="home-book-search">搜索书名或作者</label>
          <input id="home-book-search" v-model="searchText" type="search" placeholder="书名或作者，比如三体、刘慈欣" />
          <button class="primary-button" type="submit">搜索</button>
        </form>
        <RouterLink class="home-catalog-link" :to="{ name: 'catalog' }">沿着湖岸浏览全部图书 <span aria-hidden="true">→</span></RouterLink>
        <SkyBadge />
      </div>
      <section class="home-shelf" aria-labelledby="home-shelf-heading" :aria-busy="loading">
        <h2 id="home-shelf-heading">今日渔获</h2>
        <p class="home-shelf-note muted">刚浮上水面的几本书</p>
        <p v-if="loading" class="home-shelf-state" role="status">鹈鹕正在捞书…</p>
        <div v-else-if="failed" class="home-shelf-state">
          <p role="alert">书架暂时没能浮上来。</p>
          <button class="secondary-button" type="button" @click="retry++">再捞一次</button>
        </div>
        <p v-else-if="!books.length" class="home-shelf-state" role="status">湖面很安静，还没有上架的图书。</p>
        <ul v-else class="home-shelf-grid">
          <li v-for="book in books" :key="book.id">
            <RouterLink class="home-book" :to="{ name: 'book', params: { id: book.id } }">
              <BookCover :book="book" eager />
              <h3>{{ book.title }}</h3>
              <span v-if="book.author" class="home-book-author">{{ book.author }}</span>
            </RouterLink>
          </li>
        </ul>
      </section>
    </div>
    <LakeScene />
    <PelicanCatch />
  </section>
  <section class="shell list-page home-discover" aria-labelledby="home-discover-heading">
    <h2 id="home-discover-heading">继续探索</h2>
    <ul class="list-grid">
      <li class="list-card">
        <h3><RouterLink :to="{ name: 'catalog', query: { sort: 'rating_desc' } }">读者高分图书 <span aria-hidden="true">→</span></RouterLink></h3>
        <p class="description">从评分最高的书开始，看看哪些作品值得放进想读清单。</p>
      </li>
      <li class="list-card">
        <h3><RouterLink :to="{ name: 'favorites', query: { status: 'READING' } }">我的在读 <span aria-hidden="true">→</span></RouterLink></h3>
        <p class="description">回到自己的书架，接着读上次标记为「在读」的书。</p>
      </li>
      <li class="list-card">
        <h3><RouterLink :to="{ name: 'public-book-lists' }">浏览公开书单 <span aria-hidden="true">→</span></RouterLink></h3>
        <p class="description">按主题浏览其他读者整理的书单，为下一本阅读找点灵感。</p>
      </li>
    </ul>
  </section>
</template>

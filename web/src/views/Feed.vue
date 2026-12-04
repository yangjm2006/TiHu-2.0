<script setup lang="ts">
import { useRouter } from 'vue-router'
import BookCover from '../components/BookCover.vue'
import PageControls from '../components/PageControls.vue'
import ReaderAvatar from '../components/ReaderAvatar.vue'
import ReaderSearch from '../components/ReaderSearch.vue'
import { usePage } from '../composables/usePage'
import type { FeedItem, Reader } from '../models/social'
import { fetchFeed } from '../services/social'

const router = useRouter()
const { page, data, loading, error, reload } = usePage(() => null, (_, page, signal) => fetchFeed(page, signal))

const shelfVerbs = { WANT: '想读', READING: '开始读', READ: '读完了' } as const

function action(item: FeedItem) {
  if (item.type === 'REVIEW') return '写了书评'
  if (item.type === 'BOOK_LIST') return '公开了书单'
  return item.status ? shelfVerbs[item.status] : '收藏了'
}

function displayTime(value: string | null) {
  if (!value) return ''
  const time = new Date(value)
  const minutes = Math.floor((Date.now() - time.getTime()) / 60_000)
  if (Number.isNaN(minutes)) return value.slice(0, 16).replace('T', ' ')
  if (minutes < 1) return '刚刚'
  if (minutes < 60) return `${minutes} 分钟前`
  if (minutes < 24 * 60) return `${Math.floor(minutes / 60)} 小时前`
  if (minutes < 7 * 24 * 60) return `${Math.floor(minutes / 1440)} 天前`
  return value.slice(0, 10)
}

function openReader(reader: Reader) {
  void router.push({ name: 'reader', params: { id: reader.id } })
}
</script>

<template>
  <section class="shell list-page feed-page">
    <div class="section-heading">
      <div>
        <p class="eyebrow">湖面上的涟漪</p>
        <h1>关注动态</h1>
      </div>
      <button class="secondary-button" type="button" :disabled="loading" @click="reload">刷新</button>
    </div>
    <p class="muted lead">你关注的读者最近写的书评、公开的书单和读书进度，都在这里。</p>

    <p v-if="loading && !data" class="state-panel" role="status">正在看湖面上的动静…</p>
    <div v-else-if="error" class="state-panel">
      <p role="alert">{{ error }}</p>
      <button class="secondary-button" @click="reload">重试</button>
    </div>
    <div v-else-if="!data?.records.length" class="state-panel feed-empty">
      <p>湖面还很安静。关注几位读者，他们的新书评和书单会漂到这里。</p>
      <ReaderSearch label="按用户名找读者" button="去看看" @found="openReader" />
    </div>
    <template v-else>
      <ol class="feed-list" :aria-busy="loading">
        <li v-for="item in data.records" :key="item.id" class="feed-item" :data-type="item.type">
          <RouterLink class="feed-avatar" :to="{ name: 'reader', params: { id: item.reader.id } }" tabindex="-1" aria-hidden="true">
            <ReaderAvatar :username="item.reader.username" :avatar="item.reader.avatar" />
          </RouterLink>
          <div class="feed-body">
            <p class="feed-headline">
              <RouterLink class="review-author" :to="{ name: 'reader', params: { id: item.reader.id } }">{{ item.reader.username }}</RouterLink>
              <span class="muted"> {{ action(item) }} </span>
              <RouterLink v-if="item.type === 'BOOK_LIST' && item.listId" :to="{ name: 'public-book-list', params: { id: item.listId } }">「{{ item.listTitle }}」</RouterLink>
              <RouterLink v-else-if="item.bookId" :to="{ name: 'book', params: { id: item.bookId } }">《{{ item.bookTitle }}》</RouterLink>
            </p>
            <p v-if="item.content" class="description feed-content">{{ item.content }}</p>
            <time v-if="item.time" class="muted feed-time" :datetime="item.time">{{ displayTime(item.time) }}</time>
          </div>
          <RouterLink v-if="item.bookId" class="feed-cover" :to="{ name: 'book', params: { id: item.bookId } }" tabindex="-1" aria-hidden="true">
            <BookCover :book="{ id: item.bookId, title: item.bookTitle ?? '', cover: item.bookCover }" />
          </RouterLink>
        </li>
      </ol>
      <PageControls v-model="page" :pages="data.pages" />
    </template>
  </section>
</template>

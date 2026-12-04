<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import PageControls from '../components/PageControls.vue'
import ReaderAvatar from '../components/ReaderAvatar.vue'
import ReaderSearch from '../components/ReaderSearch.vue'
import { usePage } from '../composables/usePage'
import type { ConnectionKind, Reader } from '../models/social'
import { fetchConnections } from '../services/social'

const route = useRoute()
const router = useRouter()
const id = computed(() => typeof route.params.id === 'string' ? route.params.id : undefined)
const kind = computed<ConnectionKind>(() => route.query.tab === 'followers' ? 'followers' : 'followees')
const query = computed(() => ({ id: id.value, kind: kind.value }))
const { page, data, loading, error, reload } = usePage(query, fetchConnections)
const tabs = { followees: '关注', followers: '粉丝' } as const

function showReader(reader: Reader) {
  void router.push({ name: 'reader', params: { id: reader.id } })
}

function location(tab: ConnectionKind) {
  return id.value ? { name: 'reader-connections', params: { id: id.value }, query: { tab } }
    : { name: 'connections', query: { tab } }
}
</script>

<template>
  <section v-keep-height="loading" class="shell list-page">
    <RouterLink v-if="id" class="back-link" :to="{ name: 'reader', params: { id } }">← 返回读者主页</RouterLink>
    <h1>{{ id ? '关注与粉丝' : '我的关注与粉丝' }}</h1>
    <ReaderSearch v-if="!id" label="按用户名查找读者" button="打开读者主页" @found="showReader" />
    <nav class="reader-tabs" aria-label="关系列表">
      <RouterLink v-for="(label, tab) in tabs" :key="tab" class="secondary-button"
        :class="{ 'reader-tab-current': tab === kind }"
        :aria-current="tab === kind ? 'page' : undefined" :to="location(tab)">
        {{ label }}
      </RouterLink>
    </nav>
    <p v-if="loading" class="state-panel" role="status">正在加载{{ tabs[kind] }}列表…</p>
    <div v-else-if="error" class="state-panel">
      <p role="alert">{{ error }}</p>
      <button class="secondary-button" type="button" @click="reload">重新加载</button>
    </div>
    <p v-else-if="!data?.records.length" class="state-panel">暂无{{ tabs[kind] }}。</p>
    <template v-else>
      <ul class="list-books reader-rows" role="list">
        <li v-for="entry in data.records" :key="entry.id">
          <RouterLink v-if="entry.reader" class="reader-row-link" :to="{ name: 'reader', params: { id: entry.id } }">
            <ReaderAvatar :username="entry.reader.username" :avatar="entry.reader.avatar" />
            {{ entry.reader.username }}
          </RouterLink>
          <span v-else class="muted">该账号已不可用</span>
        </li>
      </ul>
      <PageControls v-model="page" :pages="data.pages" />
    </template>
  </section>
</template>

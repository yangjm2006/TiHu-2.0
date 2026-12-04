<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import PageControls from '../components/PageControls.vue'
import { usePage } from '../composables/usePage'
import { shortDate } from '../models/bottle'
import { fetchManagedBottles, moderateBottle, type ManagedBottle } from '../services/bottle'
import { requestError } from '../services/request'

const route = useRoute()
const router = useRouter()
const filter = computed<'reported' | 'all'>(() => (route.query.filter === 'all' ? 'all' : 'reported'))
const { page, data, loading, error, reload } = usePage<ManagedBottle, 'reported' | 'all'>(
  filter, (value, page, signal) => fetchManagedBottles(value, page, signal),
)

const statusLabels: Record<string, string> = {
  DRIFTING: '在漂', HELD: '被捞起', REPLIED: '已回信', HIDDEN: '举报过多，已收起', REMOVED: '已下架', WITHDRAWN: '已收回',
}

const pending = ref(false)
const failure = ref('')
const notice = ref('')

async function perform(bottle: ManagedBottle, action: 'remove' | 'restore' | 'drop-reply', question: string, message: string) {
  if (pending.value || !confirm(question)) return
  pending.value = true
  failure.value = ''
  notice.value = ''
  try {
    await moderateBottle(bottle.id, action)
    notice.value = message
    reload()
  } catch (cause) {
    failure.value = requestError(cause)
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <section v-keep-height="loading" class="shell list-page">
    <h1>漂流瓶管理</h1>
    <p class="muted lead">被举报的瓶子排在前面。同一个瓶子被举报两次会先自动收起来，在这里决定下架还是放回湖里。</p>
    <div class="filters shelf-tabs" role="group" aria-label="筛选漂流瓶">
      <button type="button" :aria-pressed="filter === 'reported'" @click="router.replace({ query: {} })">待处理的举报</button>
      <button type="button" :aria-pressed="filter === 'all'" @click="router.replace({ query: { filter: 'all' } })">全部瓶子</button>
    </div>
    <p v-if="notice" class="feedback" role="status">{{ notice }}</p>
    <p v-if="failure" class="form-error feedback" role="alert">{{ failure }}</p>
    <p v-if="loading" class="state-panel" role="status">正在加载…</p>
    <div v-else-if="error" class="state-panel">
      <p role="alert">{{ error }}</p><button class="secondary-button" @click="reload">重试</button>
    </div>
    <p v-else-if="!data?.records.length" class="state-panel">{{ filter === 'reported' ? '没有待处理的举报，湖面很平静。' : '湖里还没有瓶子。' }}</p>
    <template v-else>
      <ul class="bottle-list admin-bottles">
        <li v-for="bottle in data.records" :key="bottle.id" class="bottle-card" :data-status="bottle.status">
          <p class="muted">
            {{ bottle.sender?.username ?? '读者' }} · 《{{ bottle.bookTitle || '图书已下架' }}》 · {{ shortDate(bottle.createTime) }}
            · <strong>{{ statusLabels[bottle.status] ?? bottle.status }}</strong>
            <template v-if="bottle.reportCount"> · <span class="form-error">被举报 {{ bottle.reportCount }} 次</span></template>
          </p>
          <blockquote>{{ bottle.quote }}</blockquote>
          <p v-if="bottle.note" class="bottle-card-note">「{{ bottle.note }}」</p>
          <div v-if="bottle.reply" class="bottle-card-reply">
            <p class="muted">{{ bottle.finder?.username ?? '读者' }} 的回信：</p>
            <p class="bottle-card-reply-text">{{ bottle.reply }}</p>
          </div>
          <ul v-if="bottle.reports.length" class="admin-bottle-reports">
            <li v-for="(item, index) in bottle.reports" :key="index">
              {{ item.username ?? '读者' }} 举报了{{ item.target === 'REPLY' ? '回信' : '书摘' }}：{{ item.reason || '没写理由' }}
            </li>
          </ul>
          <div class="inline-actions">
            <button v-if="bottle.status !== 'REMOVED'" class="danger-button" :disabled="pending"
              @click="perform(bottle, 'remove', '下架整个瓶子？投放者和回信的人都看不到它了。', '瓶子已下架。')">下架瓶子</button>
            <button v-if="bottle.reply && (bottle.status === 'REPLIED' || bottle.status === 'HIDDEN')" class="secondary-button" :disabled="pending"
              @click="perform(bottle, 'drop-reply', '删除这封回信？针对书摘的举报会保留。', '回信已删除。')">只删回信</button>
            <button v-if="bottle.reportCount || bottle.status === 'HIDDEN' || bottle.status === 'REMOVED'" class="text-button" :disabled="pending"
              @click="perform(bottle, 'restore', '确认内容可以保留，并清除这个瓶子的所有举报？', '审核完成，瓶子已恢复正常状态。')">{{ bottle.status === 'REMOVED' || bottle.status === 'HIDDEN' ? '恢复瓶子' : '驳回举报' }}</button>
          </div>
        </li>
      </ul>
      <PageControls v-model="page" :pages="data.pages" />
    </template>
  </section>
</template>

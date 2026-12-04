<script setup lang="ts">
import { computed, ref, shallowRef, watch } from 'vue'
import { fetchDashboard, type DashboardDateRange } from '../services/admin'
import { requestError } from '../services/request'

const data = shallowRef<Awaited<ReturnType<typeof fetchDashboard>>>()
const maxDailyCount = computed(() => Math.max(1, ...(data.value?.reviewTrend.map(day => day.count) ?? [])))
const maxTagCount = computed(() => data.value?.tagDistribution[0]?.bookCount ?? 1)
const apiErrorRate = computed(() => {
  const activity = data.value?.apiActivity
  return activity?.requests ? (activity.errors / activity.requests * 100).toFixed(1) + '%' : '—'
})
const loading = ref(true)
const error = ref('')
const revision = ref(0)
const startDate = ref('')
const endDate = ref('')
const rangeError = ref('')
let appliedRange: DashboardDateRange | undefined

function applyRange() {
  const days = (Date.parse(endDate.value) - Date.parse(startDate.value)) / 86_400_000 + 1
  if (days < 1 || days > 90 || !Number.isFinite(days)) {
    rangeError.value = days > 90 ? '单次最多可查看 90 天（含起止日）。' : '结束日期应等于或晚于开始日期。'
    return
  }
  rangeError.value = ''
  appliedRange = { startDate: startDate.value, endDate: endDate.value }
  revision.value++
}

function resetRange() {
  rangeError.value = ''
  appliedRange = undefined
  revision.value++
}

watch(revision, async (_, __, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  loading.value = true
  error.value = ''
  try {
    const result = await fetchDashboard(controller.signal, appliedRange)
    if (!controller.signal.aborted) {
      data.value = result
      rangeError.value = ''
      startDate.value = result.period.startDate
      endDate.value = result.period.endDate
    }
  } catch (cause) {
    if (!controller.signal.aborted) error.value = requestError(cause)
  } finally {
    if (!controller.signal.aborted) loading.value = false
  }
}, { immediate: true })
</script>

<template>
  <section class="shell list-page">
    <div class="section-heading">
      <h1>数据看板</h1>
      <button class="secondary-button" :disabled="loading" @click="revision++">刷新数据</button>
    </div>
    <form class="form-panel dashboard-date-filter" @submit.prevent="applyRange" @input="rangeError = ''">
      <label class="form-field">
        开始日期
        <input v-model="startDate" type="date" required min="1000-01-01" :max="data?.period.today" :disabled="loading"
          :aria-invalid="!!rangeError" :aria-describedby="rangeError ? 'dashboard-range-error' : undefined" />
      </label>
      <label class="form-field">
        结束日期
        <input v-model="endDate" type="date" required min="1000-01-01" :max="data?.period.today" :disabled="loading"
          :aria-invalid="!!rangeError" :aria-describedby="rangeError ? 'dashboard-range-error' : undefined" />
      </label>
      <button class="primary-button" type="submit" :disabled="loading">应用日期</button>
      <button class="secondary-button" type="button" :disabled="loading" @click="resetRange">近 14 天</button>
    </form>
    <p v-if="rangeError" id="dashboard-range-error" class="form-error feedback" role="alert">{{ rangeError }}</p>
    <p v-if="loading" :class="data ? 'feedback' : 'state-panel'" role="status">{{ data ? '正在更新统计…' : '正在加载统计…' }}</p>
    <div v-else-if="error" class="state-panel">
      <p role="alert">{{ error }}{{ data ? ' 下方保留了上次加载的统计。' : '' }}</p>
      <button class="secondary-button" @click="revision++">重试</button>
    </div>
    <template v-if="data">
      <dl class="metric-grid">
        <div><dt>上架图书</dt><dd>{{ data.books }}</dd></div>
        <div><dt>图书标签</dt><dd>{{ data.tags }}</dd></div>
        <div><dt>用户</dt><dd>{{ data.users }}</dd></div>
        <div><dt>书评及回复</dt><dd>{{ data.reviews }}</dd></div>
      </dl>
      <p class="dashboard-period muted">
        书评与 API 统计日期
        <time :datetime="data.period.startDate">{{ data.period.startDate }}</time>
        至
        <time :datetime="data.period.endDate">{{ data.period.endDate }}</time>
      </p>
      <section class="form-panel daily-trend">
        <h2>API 运行情况</h2>
        <dl class="metric-grid">
          <div><dt>API 请求</dt><dd>{{ data.apiActivity.requests }}</dd></div>
          <div><dt>API 错误率</dt><dd>{{ apiErrorRate }}</dd></div>
          <div><dt>成功登录</dt><dd>{{ data.apiActivity.logins }}</dd></div>
        </dl>
        <p class="muted">
          {{ data.apiActivity.requests ? `共 ${data.apiActivity.errors} 次错误，含业务错误和 HTTP 错误。` : '暂无 API 请求记录。' }}
        </p>
      </section>
      <section class="form-panel daily-trend">
        <h2 id="dashboard-trend-heading">新增书评</h2>
        <ul class="dashboard-rank dashboard-trend" tabindex="0" aria-labelledby="dashboard-trend-heading">
          <li v-for="day in data.reviewTrend" :key="day.date">
            <time :datetime="day.date">{{ day.date.slice(5) }}</time>
            <meter :value="day.count" min="0" :max="maxDailyCount" :aria-label="day.date + '书评数量'" />
            <span>{{ day.count }} 条</span>
          </li>
        </ul>
      </section>
      <section class="form-panel daily-trend">
        <h2>图书评分排行</h2>
        <p v-if="!data.rankings.length" class="muted">暂无已评分图书。</p>
        <ol v-else class="dashboard-rank">
          <li v-for="book in data.rankings" :key="book.id">
            <RouterLink :to="{ name: 'book', params: { id: book.id } }">{{ book.title }}</RouterLink>
            <meter :value="book.averageScore ?? 0" min="0" max="10" :aria-label="book.title + '的评分'" />
            <span>{{ book.averageScore?.toFixed(1) }} 分</span>
          </li>
        </ol>
      </section>
      <section class="form-panel">
        <h2>上架图书标签分布</h2>
        <p v-if="!data.tagDistribution.length" class="muted">暂无已标注标签的上架图书。</p>
        <template v-else>
          <p class="muted">按上架图书数排列，最多展示 10 个标签。</p>
          <ol class="dashboard-rank">
            <li v-for="tag in data.tagDistribution" :key="tag.name">
              <RouterLink :to="{ name: 'catalog', query: { tag: tag.name } }">{{ tag.name }}</RouterLink>
              <meter :value="tag.bookCount" min="0" :max="maxTagCount" :aria-label="tag.name + '图书数量'" />
              <span>{{ tag.bookCount }} 本</span>
            </li>
          </ol>
        </template>
      </section>
    </template>
  </section>
</template>

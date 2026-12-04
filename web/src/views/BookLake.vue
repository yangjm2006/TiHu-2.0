<script setup lang="ts">
import { computed, ref, shallowRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import FishGlyph from '../components/FishGlyph.vue'
import { fishShapes } from '../models/fish'
import { categoryColor, fishCategory, fishKindOf, readMonth, readYear, seeded, type LakeFish } from '../models/lake'
import { fetchMyFish } from '../services/lake'
import { requestError } from '../services/request'
import { useSession } from '../stores/session'

const route = useRoute()
const router = useRouter()
const session = useSession()
const fish = shallowRef<LakeFish[]>([])
const loading = ref(true)
const error = ref('')
const retry = ref(0)
const refreshInterval = 5_000

watch([() => session.user?.id, retry], ([userId], _, onCleanup) => {
  fish.value = []
  error.value = ''
  loading.value = !!userId
  if (!userId) return

  const controller = new AbortController()
  let fetching = false
  let loaded = false

  async function refresh() {
    if (fetching || controller.signal.aborted) return
    fetching = true
    try {
      const result = await fetchMyFish(controller.signal)
      if (controller.signal.aborted) return
      fish.value = result
      error.value = ''
      loaded = true
    } catch (cause) {
      if (!loaded && !controller.signal.aborted) error.value = requestError(cause)
    } finally {
      fetching = false
      if (!controller.signal.aborted) loading.value = false
    }
  }

  function refreshWhenVisible() {
    if (document.visibilityState === 'visible') void refresh()
  }

  const timer = window.setInterval(refreshWhenVisible, refreshInterval)
  window.addEventListener('focus', refreshWhenVisible)
  document.addEventListener('visibilitychange', refreshWhenVisible)
  onCleanup(() => {
    controller.abort()
    window.clearInterval(timer)
    window.removeEventListener('focus', refreshWhenVisible)
    document.removeEventListener('visibilitychange', refreshWhenVisible)
  })
  void refresh()
}, { immediate: true })

const thisYear = new Date().getFullYear()
const years = computed(() => [...new Set([thisYear, ...fish.value.map(readYear)])].sort((a, b) => b - a))
/** 选中的年份；null 表示全部年份。默认今年，今年还没有鱼时落到最近有鱼的一年。 */
const year = computed<number | null>(() => {
  const value = route.query.year
  if (value === 'all') return null
  const picked = Number(value)
  if (Number.isInteger(picked) && years.value.includes(picked)) return picked
  if (fish.value.some(item => readYear(item) === thisYear)) return thisYear
  return fish.value.length ? readYear(fish.value[fish.value.length - 1]) : thisYear
})

function pickYear(next: number | null) {
  void router.replace({ query: { ...route.query, year: next ?? 'all' } })
}

const shown = computed(() => year.value == null ? fish.value : fish.value.filter(item => readYear(item) === year.value))

const categories = computed(() => {
  const counts = new Map<string, number>()
  for (const item of shown.value) counts.set(fishCategory(item), (counts.get(fishCategory(item)) ?? 0) + 1)
  return [...counts].sort((a, b) => b[1] - a[1]).map(([name, count]) => ({ name, count, color: categoryColor(name) }))
})

const busiestMonth = computed(() => {
  if (year.value == null || !shown.value.length) return null
  const counts = new Array<number>(13).fill(0)
  for (const item of shown.value) counts[readMonth(item)]++
  const month = counts.indexOf(Math.max(...counts))
  return { month, count: counts[month] }
})

// 每条鱼的位置、游动幅度和速度由书的 ID 决定，刷新后还在原来那片水里。
const school = computed(() => {
  const crowd = Math.min(1, Math.sqrt(48 / Math.max(shown.value.length, 1)))
  return shown.value.map(item => {
    const category = fishCategory(item)
    const size = (30 + (item.score ?? 6) * 3.2) * Math.max(crowd, .55)
    return {
      ...item,
      category,
      kind: fishKindOf(item),
      left: 18 + seeded(item.bookId, 1) * 74,
      top: 26 + seeded(item.bookId, 2) * 60,
      style: {
        '--fish': categoryColor(category),
        '--size': `${size.toFixed(1)}px`,
        '--range': (.4 + seeded(item.bookId, 3) * .6).toFixed(2),
        '--duration': `${(9 + seeded(item.bookId, 4) * 9).toFixed(1)}s`,
        '--delay': `${(-seeded(item.bookId, 5) * 18).toFixed(1)}s`,
      },
    }
  })
})

/** 按月份分组的阅读记录；全部年份时按「年-月」分组。 */
const timeline = computed(() => {
  const groups = new Map<string, LakeFish[]>()
  for (const item of shown.value) {
    const key = item.readAt.slice(0, 7)
    groups.set(key, [...groups.get(key) ?? [], item])
  }
  return [...groups].map(([key, books]) => ({
    key,
    label: year.value == null ? `${key.slice(0, 4)} 年 ${Number(key.slice(5))} 月` : `${Number(key.slice(5))} 月`,
    books,
  }))
})

function fishLabel(item: (typeof school.value)[number]) {
  const score = item.score ? `，你打了 ${item.score} 分` : ''
  return `《${item.title}》，${item.category}，一条${fishShapes[item.kind].name}，${readMonth(item)} 月读完${score}`
}

// ---------- 年度长图 ----------
const posterDialog = ref<HTMLDialogElement>()
const posterUrl = ref('')
const posterBlob = shallowRef<Blob>()
const posterBusy = ref(false)
const posterError = ref('')
const posterName = computed(() => year.value == null ? 'TiHu-我的书湖.png' : `TiHu-${year.value}-年度书湖.png`)
const canShare = computed(() => {
  const blob = posterBlob.value
  if (!blob || typeof navigator.canShare !== 'function') return false
  return navigator.canShare({ files: [new File([blob], posterName.value, { type: 'image/png' })] })
})

async function makePoster() {
  if (posterBusy.value || !shown.value.length) return
  posterBusy.value = true
  posterError.value = ''
  try {
    const { drawLakePoster } = await import('../services/lake-poster')
    const blob = await drawLakePoster({
      reader: session.user?.username ?? '我',
      year: year.value,
      fish: shown.value,
    })
    if (posterUrl.value) URL.revokeObjectURL(posterUrl.value)
    posterBlob.value = blob
    posterUrl.value = URL.createObjectURL(blob)
    posterDialog.value?.showModal()
  } catch (cause) {
    posterError.value = cause instanceof Error ? `长图没能生成：${cause.message}` : '长图没能生成，请再试一次。'
  } finally {
    posterBusy.value = false
  }
}

async function sharePoster() {
  const blob = posterBlob.value
  if (!blob) return
  try {
    await navigator.share({
      files: [new File([blob], posterName.value, { type: 'image/png' })],
      title: year.value == null ? '我的书湖' : `${year.value} 年度书湖`,
    })
  } catch {
    // 用户取消分享时什么也不做。
  }
}

function closePosterOnBackdrop(event: MouseEvent) {
  if (event.target === posterDialog.value) posterDialog.value?.close()
}
</script>

<template>
  <section class="shell list-page book-lake-page">
    <p class="eyebrow">鹈鹕的私人水域</p>
    <h1>我的书湖</h1>
    <p class="muted lead">每读完一本书，湖里就多一条鱼。鱼的颜色是书的类型，个头是你给它打的分。</p>

    <div class="filters shelf-tabs" role="group" aria-label="按年份查看">
      <button v-for="option in years" :key="option" type="button" :aria-pressed="year === option" @click="pickYear(option)">
        {{ option }}
      </button>
      <button type="button" :aria-pressed="year == null" @click="pickYear(null)">全部年份</button>
    </div>

    <p v-if="loading" class="state-panel" role="status">湖水正在变清…</p>
    <div v-else-if="error" class="state-panel">
      <p role="alert">{{ error }}</p>
      <button type="button" class="secondary-button" @click="retry++">重试</button>
    </div>
    <template v-else>
      <dl class="lake-stats">
        <div>
          <dt>{{ year == null ? '湖里一共' : `${year} 年游进来` }}</dt>
          <dd><strong>{{ shown.length }}</strong> 条鱼</dd>
        </div>
        <div>
          <dt>最常见的鱼</dt>
          <dd v-if="categories.length">
            <span class="lake-swatch" :style="{ background: categories[0].color }" aria-hidden="true"></span>{{ categories[0].name }}
            <small>{{ categories[0].count }} 本</small>
          </dd>
          <dd v-else class="muted">还没有</dd>
        </div>
        <div v-if="year != null">
          <dt>最热闹的月份</dt>
          <dd v-if="busiestMonth">{{ busiestMonth.month }} 月 <small>{{ busiestMonth.count }} 本</small></dd>
          <dd v-else class="muted">还没有</dd>
        </div>
      </dl>

      <div class="my-lake" :class="{ 'my-lake--empty': !shown.length }">
        <svg class="my-lake-surface" viewBox="0 0 1440 40" preserveAspectRatio="none" aria-hidden="true">
          <path d="M0 20 Q60 10 120 20 T240 20 T360 20 T480 20 T600 20 T720 20 T840 20 T960 20 T1080 20 T1200 20 T1320 20 T1440 20 V40 H0 Z" />
        </svg>
        <span class="my-lake-light" aria-hidden="true"></span>
        <ul v-if="shown.length" class="my-lake-school" :aria-label="`湖里的 ${shown.length} 条鱼`">
          <li v-for="item in school" :key="item.bookId" :style="{ left: `${item.left}%`, top: `${item.top}%` }">
            <RouterLink class="lake-fish-link" :to="{ name: 'book', params: { id: item.bookId } }" :style="item.style"
              :aria-label="fishLabel(item)">
              <span class="lake-fish-swim">
                <span class="lake-fish-turn">
                  <svg viewBox="0 0 40 20" aria-hidden="true">
                    <FishGlyph :kind="item.kind" />
                  </svg>
                </span>
                <span class="lake-fish-label" aria-hidden="true">{{ item.title }}</span>
              </span>
            </RouterLink>
          </li>
        </ul>
        <div v-else class="my-lake-empty">
          <p>{{ year == null ? '湖里还没有鱼。' : `${year} 年的湖面还很安静。` }}读完一本书，在详情页标记「读过」，它就会游进来。</p>
          <RouterLink class="secondary-button" :to="{ name: 'favorites', query: { status: 'READING' } }">看看在读的书</RouterLink>
        </div>
        <svg v-for="side in ['left', 'right']" :key="side" class="my-lake-reeds" :class="`my-lake-reeds--${side}`"
          viewBox="0 0 60 160" aria-hidden="true">
          <path d="M14 160 Q16 96 22 26 M28 160 Q28 110 25 62 M42 160 Q46 118 54 80" />
          <rect x="18" y="22" width="8" height="30" rx="4" /><rect x="50" y="74" width="7" height="24" rx="3.5" />
        </svg>
        <span v-for="n in 5" :key="`bubble-${n}`" class="my-lake-bubble" :style="{ '--n': n }" aria-hidden="true"></span>
      </div>

      <ul v-if="categories.length" class="lake-legend" aria-label="鱼的颜色和类型">
        <li v-for="category in categories" :key="category.name">
          <span class="lake-swatch" :style="{ background: category.color }" aria-hidden="true"></span>
          {{ category.name }} <small>{{ category.count }}</small>
        </li>
      </ul>

      <section class="lake-poster-cta" aria-labelledby="poster-heading">
        <div>
          <h2 id="poster-heading">{{ year == null ? '我的书湖长图' : `${year} 年度书湖` }}</h2>
          <p class="muted">把这片湖、这一年读过的书和最爱的类型画成一张长图，存下来或者分享给朋友。</p>
        </div>
        <button type="button" class="primary-button" :disabled="posterBusy || !shown.length" @click="makePoster">
          {{ posterBusy ? '正在画湖…' : '生成长图' }}
        </button>
        <p v-if="posterError" class="form-error" role="alert">{{ posterError }}</p>
      </section>

      <section v-if="timeline.length" class="lake-timeline" aria-labelledby="timeline-heading">
        <h2 id="timeline-heading">游进来的顺序</h2>
        <ol>
          <li v-for="group in timeline" :key="group.key">
            <h3>{{ group.label }}</h3>
            <ul>
              <li v-for="item in group.books" :key="item.bookId">
                <span class="lake-swatch" :style="{ background: categoryColor(fishCategory(item)) }" aria-hidden="true"></span>
                <RouterLink :to="{ name: 'book', params: { id: item.bookId } }">{{ item.title }}</RouterLink>
                <small class="lake-timeline-scores muted">
                  {{ item.averageScore == null ? '暂无站内评分' : `站内 ${item.averageScore.toFixed(1)} 分` }}
                  <template v-if="item.score != null"> · 我的 {{ item.score }} 分</template>
                </small>
              </li>
            </ul>
          </li>
        </ol>
      </section>
    </template>

    <dialog ref="posterDialog" class="poster-dialog" aria-labelledby="poster-dialog-title" @click="closePosterOnBackdrop">
      <div class="poster-dialog-body">
        <div class="poster-dialog-head">
          <h2 id="poster-dialog-title">{{ year == null ? '我的书湖' : `${year} 年度书湖` }}</h2>
          <button type="button" class="text-button" aria-label="关闭" @click="posterDialog?.close()">×</button>
        </div>
        <img v-if="posterUrl" class="poster-preview" :src="posterUrl"
          :alt="`${year == null ? '我的书湖' : `${year} 年度书湖`}长图，共 ${shown.length} 本书`" />
        <div class="catch-actions">
          <a class="primary-button" :href="posterUrl" :download="posterName" autofocus>保存长图</a>
          <button v-if="canShare" type="button" class="secondary-button" @click="sharePoster">分享</button>
          <span class="muted catch-note">手机上也可以长按图片保存</span>
        </div>
      </div>
    </dialog>
  </section>
</template>

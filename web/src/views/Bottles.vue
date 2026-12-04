<script setup lang="ts">
import { computed, nextTick, ref, shallowRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ReaderName from '../components/ReaderName.vue'
import {
  bottleFate, bottleTextError, shortDate, textLength,
  type Bottle, type BottleOverview,
} from '../models/bottle'
import type { Favorite } from '../models/reading'
import {
  fetchBottles, pickBottle, releaseBottle, replyBottle, reportBottle, throwBottle, withdrawBottle,
} from '../services/bottle'
import { badgeNewsText, newBadgeNames } from '../services/badge'
import { fetchBook } from '../services/catalog'
import { fetchFavorites } from '../services/reading'
import { ApiError, requestError } from '../services/request'
import { useSession } from '../stores/session'

const route = useRoute()
const router = useRouter()
const session = useSession()
/** 刚得到的徽章，扔瓶子或回信之后提示一次 */
const badgeNews = ref('')

async function checkBadges() {
  badgeNews.value = ''
  const user = session.user?.id
  if (user) badgeNews.value = badgeNewsText(await newBadgeNames(user))
}
const overview = shallowRef<BottleOverview>()
const loading = ref(true)
const loadError = ref('')
const revision = ref(0)

watch(revision, async (_, __, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  loadError.value = ''
  try {
    const result = await fetchBottles(controller.signal)
    if (!controller.signal.aborted) overview.value = result
  } catch (cause) {
    if (!controller.signal.aborted) loadError.value = requestError(cause)
  } finally {
    if (!controller.signal.aborted) loading.value = false
  }
}, { immediate: true })

const limits = computed(() => overview.value?.limits)
const throwsLeft = computed(() => Math.max(0, (limits.value?.throwPerDay ?? 0) - (overview.value?.today.thrown ?? 0)))
const picksLeft = computed(() => Math.max(0, (limits.value?.pickPerDay ?? 0) - (overview.value?.today.picked ?? 0)))
/** 湖面上画几个瓶子 */
const floating = computed(() => Math.min(overview.value?.inLake ?? 0, 5))

/* ---------- 选书：书架上的书，加上从书页带过来的那本 ---------- */
const shelf = ref<{ id: string; title: string }[]>([])
const shelfLoaded = ref(false)
const bookId = ref('')

watch(() => route.query.book, async (value, _, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  const books: Favorite[] = []
  try {
    for (let page = 1; page <= 3; page++) {
      const result = await fetchFavorites(null, page, controller.signal)
      books.push(...result.records)
      if (page >= result.pages) break
    }
  } catch { /* 书架读不到就只用带过来的那本 */ }
  const options = books.map(book => ({ id: book.bookId, title: book.title }))
  const wanted = typeof value === 'string' && /^\d+$/.test(value) ? value : ''
  if (wanted && !options.some(book => book.id === wanted)) {
    try {
      const detail = await fetchBook(wanted, controller.signal)
      options.unshift({ id: detail.bookInfo.id, title: detail.bookInfo.title })
    } catch { /* 书不存在就忽略 */ }
  }
  if (controller.signal.aborted) return
  shelf.value = options
  shelfLoaded.value = true
  if (wanted && options.some(book => book.id === wanted)) bookId.value = wanted
  else if (!options.some(book => book.id === bookId.value)) bookId.value = options[0]?.id ?? ''
}, { immediate: true })

/* ---------- 扔瓶子 ---------- */
const quote = ref('')
const note = ref('')
const throwing = ref(false)
const throwError = ref('')
const throwNotice = ref('')
/** 每扔一次加一，让湖面上播放一次「扔进水里」的动画 */
const splash = ref(0)

async function submitThrow() {
  if (throwing.value || !limits.value) return
  throwError.value = ''
  throwNotice.value = ''
  const problem = !bookId.value ? '先选一本书。'
    : bottleTextError(quote.value, limits.value.quoteMax, '书摘')
      || bottleTextError(note.value, limits.value.noteMax, '附言', false)
      || (quote.value.trim().split('\n').length > 4 ? '书摘最多 4 行。' : '')
  if (problem) {
    throwError.value = problem
    return
  }
  throwing.value = true
  try {
    const bottle = await throwBottle(bookId.value, quote.value, note.value)
    quote.value = ''
    note.value = ''
    splash.value++
    throwNotice.value = `瓶子顺着水漂走了。《${bottle.book.title}》里的这句话，会漂到某位读者手里。`
    tab.value = 'thrown'
    revision.value++
    void checkBadges()
  } catch (cause) {
    throwError.value = requestError(cause)
  } finally {
    throwing.value = false
  }
}

/* ---------- 捞瓶子、回信 ---------- */
const picking = ref(false)
const pickError = ref('')
const pickNotice = ref('')
const reply = ref('')
const reporting = ref(false)
const reason = ref('')
const replyInput = ref<HTMLInputElement>()
/** 刚捞起来的瓶子播放一次浮上来的动画 */
const fresh = ref('')

async function pick() {
  if (picking.value) return
  picking.value = true
  pickError.value = ''
  pickNotice.value = ''
  try {
    const bottle = await pickBottle()
    fresh.value = bottle.id
    if (overview.value) {
      overview.value = {
        ...overview.value,
        holding: bottle,
        inLake: Math.max(0, overview.value.inLake - 1),
        today: { ...overview.value.today, picked: overview.value.today.picked + 1 },
      }
    }
    reply.value = ''
    reporting.value = false
    await nextTick()
    replyInput.value?.focus({ preventScroll: true })
  } catch (cause) {
    pickError.value = requestError(cause)
    if (cause instanceof ApiError && [404, 409, 429].includes(cause.code)) revision.value++
  } finally {
    picking.value = false
  }
}

async function act(action: () => Promise<unknown>, success: string) {
  if (picking.value) return
  picking.value = true
  pickError.value = ''
  pickNotice.value = ''
  try {
    await action()
    pickNotice.value = success
    reply.value = ''
    reason.value = ''
    reporting.value = false
    revision.value++
  } catch (cause) {
    pickError.value = requestError(cause)
    if (cause instanceof ApiError && [403, 404, 409].includes(cause.code)) revision.value++
  } finally {
    picking.value = false
  }
}

function sendReply() {
  const bottle = overview.value?.holding
  if (!limits.value || !bottle) return
  const problem = bottleTextError(reply.value, limits.value.replyMax, '回信')
  if (problem) {
    pickError.value = problem
    return
  }
  void act(() => replyBottle(bottle.id, reply.value), `回信装好了，${bottle.sender?.username ?? '投放者'}下次来湖边就能看到。`)
    .then(() => { if (!pickError.value) void checkBadges() })
}

function release() {
  const bottle = overview.value?.holding
  if (!bottle || !confirm('把瓶子放回湖里？它会漂向别人，不会再回到你这里。')) return
  void act(() => releaseBottle(bottle.id), '瓶子放回湖里了。')
}

function report() {
  const bottle = overview.value?.holding
  if (!bottle) return
  if (textLength(reason.value) > 100) {
    pickError.value = '举报理由最多 100 个字。'
    return
  }
  void act(() => reportBottle(bottle.id, reason.value), '收到举报，瓶子已经从你手里拿走了，管理员会看一看。')
}

/* ---------- 列表 ---------- */
const tab = ref<'thrown' | 'found'>('thrown')
const listError = ref('')
const listNotice = ref('')
const listPending = ref(false)
const reportingReply = ref('')
const replyReason = ref('')
const shown = computed(() => (tab.value === 'thrown' ? overview.value?.thrown : overview.value?.found) ?? [])

async function listAct(action: () => Promise<unknown>, success: string) {
  if (listPending.value) return
  listPending.value = true
  listError.value = ''
  listNotice.value = ''
  try {
    await action()
    listNotice.value = success
    reportingReply.value = ''
    replyReason.value = ''
    revision.value++
  } catch (cause) {
    listError.value = requestError(cause)
  } finally {
    listPending.value = false
  }
}

function withdraw(bottle: Bottle) {
  if (confirm('把这个瓶子捞回来？捞回来以后就不会再漂了。')) {
    void listAct(() => withdrawBottle(bottle.id), '瓶子捞回来了。')
  }
}

function reportReply(bottle: Bottle) {
  if (textLength(replyReason.value) > 100) {
    listError.value = '举报理由最多 100 个字。'
    return
  }
  void listAct(() => reportBottle(bottle.id, replyReason.value), '收到举报，这条回信不再显示，管理员会看一看。')
}

function clearBookQuery() {
  if (route.query.book) void router.replace({ query: { ...route.query, book: undefined } })
}
</script>

<template>
  <section class="shell list-page bottle-page">
    <p class="eyebrow">漂流瓶书评</p>
    <h1>把一句话交给湖水</h1>
    <p class="muted lead">把读到的一句话装进瓶子扔进湖里，它会随机漂到另一位读者手里；捞到瓶子的人可以回你一句。</p>

    <div class="bottle-lake" :data-count="floating" aria-hidden="true">
      <svg class="bottle-lake-surface" viewBox="0 0 400 20" preserveAspectRatio="none"><path d="M0 10 Q25 4 50 10 T100 10 T150 10 T200 10 T250 10 T300 10 T350 10 T400 10 V0 H0 Z" /></svg>
      <span v-for="n in floating" :key="n" class="bottle-float" :style="{ '--n': n }">
        <svg viewBox="0 0 20 40"><path class="bottle-glass" d="M8 2 H12 V8 L15 13 V35 Q15 38 12 38 H8 Q5 38 5 35 V13 L8 8 Z" /><rect class="bottle-cork" x="7.5" y="1" width="5" height="5" rx="1" /><path class="bottle-paper" d="M7.5 18 H12.5 V31 H7.5 Z" /></svg>
      </span>
      <span v-if="splash" :key="`splash-${splash}`" class="bottle-toss">
        <svg viewBox="0 0 20 40"><path class="bottle-glass" d="M8 2 H12 V8 L15 13 V35 Q15 38 12 38 H8 Q5 38 5 35 V13 L8 8 Z" /><rect class="bottle-cork" x="7.5" y="1" width="5" height="5" rx="1" /><path class="bottle-paper" d="M7.5 18 H12.5 V31 H7.5 Z" /></svg>
      </span>
      <span v-if="splash" :key="`ring-${splash}`" class="bottle-splash"></span>
      <p class="bottle-lake-caption">
        <template v-if="overview">湖上还有 <strong>{{ overview.inLake }}</strong> 个瓶子在漂</template>
      </p>
    </div>

    <p v-if="badgeNews" class="lake-new-fish badge-news bottle-badge-news" role="status">
      {{ badgeNews }}<RouterLink :to="{ name: 'account' }">去徽章墙看看 <span aria-hidden="true">→</span></RouterLink>
    </p>
    <p v-if="loading" class="state-panel" role="status">正在看看湖面上漂着什么…</p>
    <div v-else-if="loadError && !overview" class="state-panel">
      <p role="alert">{{ loadError }}</p>
      <button class="secondary-button" type="button" @click="loading = true; revision++">再看一次</button>
    </div>

    <template v-if="overview && limits">
      <div class="bottle-panels">
        <form class="form-panel bottle-throw" @submit.prevent="submitThrow">
          <h2>扔一个瓶子</h2>
          <label class="form-field">出自哪本书
            <select v-model="bookId" :disabled="throwing || !shelf.length" @change="clearBookQuery">
              <option v-if="!shelf.length" value="">{{ shelfLoaded ? '书架上还没有书' : '正在翻书架…' }}</option>
              <option v-for="book in shelf" :key="book.id" :value="book.id">《{{ book.title }}》</option>
            </select>
          </label>
          <p v-if="shelfLoaded && !shelf.length" class="muted bottle-hint">
            先在<RouterLink :to="{ name: 'catalog' }">图书广场</RouterLink>把书收进书架，或者在书页上点「装进漂流瓶」。
          </p>
          <label class="form-field">书摘
            <textarea v-model="quote" rows="3" :maxlength="limits.quoteMax * 2" :disabled="throwing"
              placeholder="读到心里的那一句，原文照抄就好。" />
            <span class="field-hint" :data-over="textLength(quote) > limits.quoteMax">{{ textLength(quote) }} / {{ limits.quoteMax }}</span>
          </label>
          <label class="form-field"><span>附一句话<span class="muted">（可以不写）</span></span>
            <input v-model="note" :maxlength="limits.noteMax * 2" :disabled="throwing" placeholder="为什么想把它扔进湖里？" />
            <span class="field-hint" :data-over="textLength(note) > limits.noteMax">{{ textLength(note) }} / {{ limits.noteMax }}</span>
          </label>
          <div class="bottle-actions">
            <button class="primary-button" :disabled="throwing || !throwsLeft || !bookId">{{ throwing ? '正在扔…' : '扔进湖里' }}</button>
            <span class="muted">{{ throwsLeft ? `今天还能扔 ${throwsLeft} 个` : '今天的瓶子扔完了，明天再来' }}</span>
          </div>
          <p class="muted bottle-rule">瓶子里不能放链接。捞到的人觉得不合适可以举报，被举报两次会先收起来，等管理员看过。</p>
          <p v-if="throwNotice" class="feedback" role="status">{{ throwNotice }}</p>
          <p v-if="throwError" class="form-error" role="alert">{{ throwError }}</p>
        </form>

        <section class="form-panel bottle-catch" aria-labelledby="bottle-catch-title">
          <h2 id="bottle-catch-title">{{ overview.holding ? '你捞到了一个瓶子' : '捞一个瓶子' }}</h2>

          <article v-if="overview.holding" class="bottle-letter" :data-rise="fresh === overview.holding.id">
            <p v-if="overview.holding.sender" class="bottle-letter-from">
              来自<ReaderName :reader="overview.holding.sender" />的瓶子
            </p>
            <blockquote>{{ overview.holding.quote }}</blockquote>
            <p class="bottle-letter-book">
              —— <span v-if="overview.holding.book.removed">《{{ overview.holding.book.title }}》（已下架）</span>
              <RouterLink v-else :to="{ name: 'book', params: { id: overview.holding.book.id } }">《{{ overview.holding.book.title }}》</RouterLink>
              <template v-if="overview.holding.book.author">{{ overview.holding.book.author }}</template>
            </p>
            <p v-if="overview.holding.note" class="bottle-letter-note">「{{ overview.holding.note }}」</p>
          </article>

          <template v-if="overview.holding">
            <form v-if="!reporting" class="bottle-reply" @submit.prevent="sendReply">
              <label class="sr-only" for="bottle-reply">回一句话</label>
              <input id="bottle-reply" ref="replyInput" v-model="reply" :maxlength="limits.replyMax * 2" :disabled="picking"
                placeholder="回一句话，会装回瓶子漂回去" autocomplete="off" />
              <button class="primary-button" :disabled="picking">回信</button>
              <span class="field-hint" :data-over="textLength(reply) > limits.replyMax">{{ textLength(reply) }} / {{ limits.replyMax }}</span>
            </form>
            <form v-else class="bottle-report" @submit.prevent="report">
              <label class="form-field"><span>为什么举报<span class="muted">（可以不写）</span></span>
                <input v-model="reason" maxlength="200" :disabled="picking" placeholder="比如：广告、骂人、不是书里的话" />
              </label>
              <div class="inline-actions">
                <button class="danger-button" :disabled="picking">确认举报</button>
                <button type="button" class="text-button" :disabled="picking" @click="reporting = false">算了</button>
              </div>
            </form>
            <div v-if="!reporting" class="inline-actions bottle-secondary">
              <button type="button" class="text-button" :disabled="picking" @click="release">放回湖里</button>
              <button type="button" class="text-button" :disabled="picking" @click="reporting = true">举报</button>
              <span class="muted">{{ limits.holdDays }} 天不回，瓶子会自己漂走。</span>
            </div>
          </template>

          <div v-else class="bottle-catch-empty">
            <button type="button" class="bottle-catch-button" :disabled="picking || !picksLeft" @click="pick">
              <svg viewBox="0 0 48 48" aria-hidden="true"><path d="M6 30 Q14 24 24 30 T42 30" /><path d="M20 8 H28 V14 L31 18 V38 Q31 41 28 41 H20 Q17 41 17 38 V18 L20 14 Z" /></svg>
              <span>{{ picking ? '正在捞…' : '伸手捞一个' }}</span>
            </button>
            <p class="muted">
              <template v-if="!picksLeft">今天已经捞了 {{ limits.pickPerDay }} 个，明天再来。</template>
              <template v-else-if="!overview.inLake">湖面上暂时没有漂来的瓶子，过一会儿再来看看。</template>
              <template v-else>今天还能捞 {{ picksLeft }} 个。瓶子来自随便哪位读者，捞起来之后可以回一句。</template>
            </p>
          </div>
          <p v-if="pickNotice" class="feedback" role="status">{{ pickNotice }}</p>
          <p v-if="pickError" class="form-error" role="alert">{{ pickError }}</p>
        </section>
      </div>

      <div class="filters shelf-tabs bottle-tabs" role="group" aria-label="切换瓶子列表">
        <button type="button" :aria-pressed="tab === 'thrown'" @click="tab = 'thrown'">
          我扔出的瓶子<span class="tab-count">{{ overview.thrown.length }}</span>
          <span v-if="overview.freshReplies" class="unread-badge">{{ overview.freshReplies }}<span class="sr-only"> 封新回信</span></span>
        </button>
        <button type="button" :aria-pressed="tab === 'found'" @click="tab = 'found'">
          我回过的瓶子<span class="tab-count">{{ overview.found.length }}</span>
        </button>
      </div>
      <p v-if="listNotice" class="feedback" role="status">{{ listNotice }}</p>
      <p v-if="listError" class="form-error" role="alert">{{ listError }}</p>

      <p v-if="!shown.length" class="state-panel bottle-empty">
        {{ tab === 'thrown' ? '还没扔过瓶子。挑一句喜欢的话，扔进湖里试试。' : '还没回过瓶子。捞一个看看，湖那边是谁。' }}
      </p>
      <ul v-else class="bottle-list">
        <li v-for="bottle in shown" :key="bottle.id" class="bottle-card" :data-status="bottle.status" :data-fresh="bottle.fresh">
          <blockquote>{{ bottle.quote }}</blockquote>
          <p class="bottle-card-book">
            <span v-if="bottle.book.removed">《{{ bottle.book.title }}》（已下架）</span>
            <RouterLink v-else :to="{ name: 'book', params: { id: bottle.book.id } }">《{{ bottle.book.title }}》</RouterLink>
            <span class="muted">
              <template v-if="tab === 'thrown'">{{ shortDate(bottle.createTime) }} 扔出</template>
              <template v-else-if="bottle.sender">来自<ReaderName :reader="bottle.sender" /></template>
            </span>
          </p>
          <p v-if="bottle.note" class="bottle-card-note">「{{ bottle.note }}」</p>

          <div v-if="bottle.reply" class="bottle-card-reply">
            <p class="muted">
              <span v-if="bottle.fresh" class="bottle-new">新回信</span>
              <template v-if="tab === 'thrown' && bottle.finder">捞到它的<ReaderName :reader="bottle.finder" />回你：</template>
              <template v-else>你回了：</template>
              <span class="bottle-card-time">{{ shortDate(bottle.replyAt) }}</span>
            </p>
            <p class="bottle-card-reply-text">{{ bottle.reply }}</p>
          </div>
          <p v-else-if="tab === 'thrown'" class="bottle-fate muted">
            <span class="bottle-fate-dot" aria-hidden="true"></span>{{ bottle.replyReported ? '你举报了这条回信，它不再显示' : bottleFate[bottle.status] }}
          </p>

          <div v-if="tab === 'thrown'" class="inline-actions bottle-card-actions">
            <button v-if="bottle.status === 'DRIFTING' || (bottle.status === 'HIDDEN' && !bottle.replyReported)" type="button" class="text-button"
              :disabled="listPending" @click="withdraw(bottle)">捞回来</button>
            <template v-if="bottle.reply">
              <form v-if="reportingReply === bottle.id" class="bottle-report" @submit.prevent="reportReply(bottle)">
                <label class="sr-only" :for="`reply-reason-${bottle.id}`">为什么举报这条回信</label>
                <input :id="`reply-reason-${bottle.id}`" v-model="replyReason" maxlength="200" :disabled="listPending" placeholder="举报理由（可以不写）" />
                <button class="danger-button" :disabled="listPending">确认举报</button>
                <button type="button" class="text-button" :disabled="listPending" @click="reportingReply = ''">算了</button>
              </form>
              <button v-else type="button" class="text-button" :disabled="listPending" @click="reportingReply = bottle.id; replyReason = ''">举报回信</button>
            </template>
          </div>
        </li>
      </ul>
    </template>
  </section>
</template>

<script setup lang="ts">
// 鹈鹕捕鱼：点一下湖面，鹈鹕从天上俯冲入水，叼着一本书浮上来，再翻开一张「渔获卡」。
// 动画用 Web Animations API 驱动，prefers-reduced-motion 时跳过俯冲，卡片直接显示。
import { computed, nextTick, ref } from 'vue'
import BookCover from './BookCover.vue'
import FishGlyph from './FishGlyph.vue'
import { randomFishKind } from '../models/fish'
import { rarityLabels, type LakeCatch } from '../models/lake'
import { catchBook } from '../services/lake'
import { setReadingStatus } from '../services/reading'
import { ApiError, requestError } from '../services/request'
import { useSession } from '../stores/session'

const session = useSession()
const layer = ref<HTMLElement>()
const diver = ref<HTMLElement>()
const dialog = ref<HTMLDialogElement>()

const busy = ref(false)
const result = ref<LakeCatch>()
const error = ref('')
const revealed = ref(false)
const casts = ref(0)
const splash = ref({ key: 0, x: 0 })
const saving = ref(false)
const saved = ref(false)
const saveError = ref('')
/** 「点一下湖面」提示里的小鱼，每捞一网换一种。 */
const hintFish = ref(randomFishKind())
/** 这一轮捞过的书，带给后端避免连着捞到同一本。 */
let caught: string[] = []
let diveAnimations: Animation[] = []

const reduceMotion = () => window.matchMedia('(prefers-reduced-motion: reduce)').matches
const wait = (ms: number) => new Promise(resolve => setTimeout(resolve, ms))

const reason = computed(() => {
  const value = result.value
  if (!value) return ''
  if (value.personalized && value.matchedTags.length) {
    return `你常读${value.matchedTags.map(tag => `「${tag}」`).join('')}，鹈鹕照着这个口味捞的。`
  }
  if (value.personalized) return '这本不在你常去的水域，换换口味试试？'
  if (session.user) return '给喜欢的书打分或加入书架，鹈鹕就能按你的口味捞书。'
  return '湖里口碑不错的一本。登录后，鹈鹕会照着你的阅读口味去捞。'
})

const snippet = computed(() => {
  const text = result.value?.book.description?.trim()
  if (!text) return ''
  const chars = Array.from(text)
  return chars.length > 72 ? `${chars.slice(0, 72).join('')}…` : text
})

async function fetchCatch() {
  try {
    let next: LakeCatch
    try {
      next = await catchBook(caught, !!session.user)
    } catch (cause) {
      // 这一轮把湖里的书都捞了一遍：清空记录，重新开始。
      if (!(cause instanceof ApiError && cause.code === 404 && caught.length)) throw cause
      caught = []
      next = await catchBook(caught, !!session.user)
    }
    caught.push(next.book.id)
    result.value = next
  } catch (cause) {
    result.value = undefined
    error.value = requestError(cause)
  }
}

function dive(x: number, width: number, height: number) {
  const el = diver.value
  if (!el) return
  const book = el.querySelector<SVGElement>('.catch-diver-book')
  const top = -height * 1.25
  const surface = height * 0.46
  const duration = 3000
  // 从左边飞进来，在落点上方压低俯冲；叼着书浮出水面后，一路向右飞出画面。
  diveAnimations.forEach(animation => animation.cancel())
  diveAnimations = [
    el.animate([
      { offset: 0, opacity: 0, transform: `translate(-120px, ${top * 1.1}px) rotate(4deg) scale(1)` },
      { offset: .03, opacity: 1, transform: `translate(-100px, ${top * 1.09}px) rotate(3deg) scale(1)`, easing: 'ease-in-out' },
      { offset: .34, opacity: 1, transform: `translate(${Math.max(x - 170, -60)}px, ${top}px) rotate(-2deg) scale(1)`, easing: 'ease-in-out' },
      { offset: .44, opacity: 1, transform: `translate(${x - 70}px, ${top * .84}px) rotate(20deg) scale(1)`, easing: 'cubic-bezier(.55, 0, .9, .4)' },
      { offset: .52, opacity: 1, transform: `translate(${x - 6}px, ${surface}px) rotate(72deg) scale(.96)`, easing: 'linear' },
      { offset: .55, opacity: 0, transform: `translate(${x - 2}px, ${surface + 24}px) rotate(78deg) scale(.86)` },
      { offset: .66, opacity: 0, transform: `translate(${x}px, ${surface + 10}px) rotate(-40deg) scale(.9)`, easing: 'cubic-bezier(.2, .8, .3, 1)' },
      { offset: .74, opacity: 1, transform: `translate(${x + 10}px, ${surface * .2}px) rotate(-32deg) scale(1)`, easing: 'ease-out' },
      { offset: .84, opacity: 1, transform: `translate(${x + (width - x) * .45 + 40}px, ${top * .7}px) rotate(-12deg) scale(1)`, easing: 'ease-in' },
      { offset: .97, opacity: 1, transform: `translate(${width + 110}px, ${top * .95}px) rotate(-4deg) scale(1)` },
      { offset: 1, opacity: 0, transform: `translate(${width + 130}px, ${top}px) rotate(-4deg) scale(1)` },
    ], { duration, fill: 'forwards' }),
  ]
  if (book) {
    diveAnimations.push(book.animate([
      { offset: 0, opacity: 0 }, { offset: .64, opacity: 0 }, { offset: .68, opacity: 1 }, { offset: 1, opacity: 1 },
    ], { duration, fill: 'forwards' }))
  }
  // 入水那一刻溅起水花
  setTimeout(() => { splash.value = { key: splash.value.key + 1, x } }, duration * .51)
}

async function cast(event?: MouseEvent) {
  if (busy.value || !layer.value) return
  busy.value = true
  hintFish.value = randomFishKind(hintFish.value)
  error.value = ''
  saved.value = false
  saveError.value = ''
  revealed.value = false
  dialog.value?.close()

  const rect = layer.value.getBoundingClientRect()
  // 键盘触发的 click 没有坐标（detail 为 0），这时落在湖面中间。
  const x = event && event.detail > 0 ? event.clientX - rect.left : rect.width / 2
  const motion = !reduceMotion()
  if (motion) dive(x, rect.width, rect.height)
  await Promise.all([fetchCatch(), motion ? wait(2950) : Promise.resolve()])

  casts.value++
  busy.value = false
  await nextTick()
  dialog.value?.showModal()
  if (motion) await wait(260)
  revealed.value = true
}

function close() {
  dialog.value?.close()
}

function closeOnBackdrop(event: MouseEvent) {
  if (event.target === dialog.value) close()
}

function again() {
  close()
  void cast()
}

async function keep() {
  const book = result.value?.book
  if (!book || saving.value || saved.value) return
  saving.value = true
  saveError.value = ''
  try {
    await setReadingStatus(book.id, 'WANT')
    if (result.value?.book.id === book.id) saved.value = true
  } catch (cause) {
    if (result.value?.book.id === book.id) saveError.value = requestError(cause)
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div ref="layer" class="lake-catch">
    <button class="lake-catch-water" type="button" :aria-disabled="busy" @click="cast">
      <span class="lake-catch-hint">
        <svg viewBox="0 0 40 20" aria-hidden="true"><FishGlyph :kind="hintFish" /></svg>
        {{ busy ? '鹈鹕正在捞…' : '点一下湖面，让鹈鹕捞一本' }}
      </span>
    </button>

    <div ref="diver" class="catch-diver" :data-rarity="result?.rarity" aria-hidden="true">
      <svg viewBox="0 0 120 50">
        <path class="catch-diver-wing catch-diver-wing--back" d="M54 22 Q44 4 22 1 Q36 12 44 24 Z" />
        <ellipse cx="58" cy="26" rx="22" ry="7.5" />
        <path d="M36 25 L26 28 L36 30 Z" />
        <circle cx="82" cy="20" r="5.2" />
        <path class="catch-diver-beak" d="M86 18.5 L113 22.5 L111 24.6 L87 23 Z" />
        <path class="catch-diver-pouch" d="M87 23 L111 24.6 C104 32 94 32 88 26.5 Z" />
        <g class="catch-diver-book">
          <rect x="92" y="23" width="15" height="11" rx="1.5" transform="rotate(-12 99 28)" />
          <path d="M94 25.5 L104 23.4" transform="rotate(-12 99 28)" />
        </g>
        <path class="catch-diver-wing catch-diver-wing--front" d="M60 24 Q52 -2 28 -4 Q44 10 50 26 Z" />
      </svg>
    </div>

    <span v-if="splash.key" :key="splash.key" class="catch-splash" :style="{ left: `${splash.x}px` }" aria-hidden="true">
      <i class="catch-ring" /><i class="catch-ring catch-ring--2" />
      <i v-for="n in 6" :key="n" class="catch-drop" :style="{ '--i': n }" />
    </span>

    <p class="sr-only" role="status">{{ busy ? '鹈鹕正在湖里捞书…' : '' }}</p>

    <dialog ref="dialog" class="catch-dialog" aria-labelledby="catch-title" @click="closeOnBackdrop">
      <div class="catch-card" :class="{ 'is-revealed': revealed }" :data-rarity="result?.rarity ?? 'NONE'">
        <div class="catch-card-inner">
          <div class="catch-face catch-face--back" aria-hidden="true">
            <img src="/tihu-logo.svg" alt="" width="72" height="72" />
            <span>湖面浮上来一样东西…</span>
          </div>
          <div class="catch-face catch-face--front">
            <button type="button" class="catch-close text-button" aria-label="关闭" @click="close">×</button>
            <template v-if="result">
              <p class="catch-eyebrow">
                <span class="rarity-badge" :data-rarity="result.rarity">{{ rarityLabels[result.rarity] }}</span>
                <span>鹈鹕的第 {{ casts }} 网</span>
              </p>
              <div class="catch-book">
                <BookCover :book="result.book" eager />
                <div>
                  <h2 id="catch-title">{{ result.book.title }}</h2>
                  <p class="muted">{{ result.book.author || '作者未录入' }}</p>
                  <p v-if="result.book.ratingCount && result.book.averageScore != null" class="score">
                    {{ result.book.averageScore.toFixed(1) }} 分 · {{ result.book.ratingCount }} 人评分
                  </p>
                  <ul v-if="result.book.tags?.length" class="catch-tags">
                    <li v-for="tag in result.book.tags" :key="tag" :class="{ 'is-match': result.matchedTags.includes(tag) }">{{ tag }}</li>
                  </ul>
                </div>
              </div>
              <p class="catch-reason">{{ reason }}</p>
              <p v-if="snippet" class="catch-snippet">{{ snippet }}</p>
              <div class="catch-actions">
                <RouterLink class="primary-button" autofocus :to="{ name: 'book', params: { id: result.book.id } }">
                  去看看这本 <span aria-hidden="true">→</span>
                </RouterLink>
                <template v-if="session.user">
                  <span v-if="result.onShelf" class="muted catch-note">这本已经在你的书架上</span>
                  <button v-else type="button" class="secondary-button" :disabled="saving || saved" @click="keep">
                    {{ saved ? '已收进想读 ✓' : saving ? '正在收进…' : '收进想读' }}
                  </button>
                </template>
                <RouterLink v-else class="secondary-button" :to="{ name: 'login', query: { next: '/' } }">登录后按口味捞</RouterLink>
                <button type="button" class="text-button" :disabled="saving" @click="again">放回湖里，再捞一次</button>
              </div>
              <p v-if="saveError" class="form-error" role="alert">{{ saveError }}</p>
            </template>
            <template v-else>
              <h2 id="catch-title">鹈鹕空着嘴回来了</h2>
              <p class="catch-reason" role="alert">{{ error || '湖面太安静，这一网什么也没捞到。' }}</p>
              <div class="catch-actions">
                <button type="button" class="primary-button" autofocus @click="again">再捞一次</button>
              </div>
            </template>
          </div>
        </div>
      </div>
    </dialog>
  </div>
</template>

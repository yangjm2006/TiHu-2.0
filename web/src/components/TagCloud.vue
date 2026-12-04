<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import type { CatalogTag } from '../models/catalog'

/**
 * 湖面标签：每个标签是一枚浮在湖面上的浮漂。
 * 书越多，浮漂越大、颜色越深；最大的几枚漂在湖心。
 * 只用 transform 做轻微的上下浮动，不会挤动布局；系统要求减少动态时完全静止。
 */
const props = defineProps<{ tags: CatalogTag[]; activeTag: string }>()
const emit = defineEmits<{ select: [name: string] }>()

const search = ref('')
const expanded = ref(false)
const narrow = ref(false)

const normalize = (name: string) => name.trim().normalize('NFKC').toLocaleLowerCase()
const needle = computed(() => normalize(search.value))

type Float = CatalogTag & { tier: 1 | 2 | 3 | 4 | 5; order: number }

/** 按书的数量排序，再按对数比例分成五档大小。 */
const floats = computed<Float[]>(() => {
  const sorted = [...props.tags]
    .filter(tag => tag.name.trim())
    .sort((a, b) => b.bookCount - a.bookCount || a.name.localeCompare(b.name, 'zh-CN'))
  const counts = sorted.map(tag => Math.max(1, tag.bookCount))
  const high = Math.log(Math.max(1, ...counts))
  const low = Math.log(Math.min(...counts, Infinity) || 1)
  return sorted.map((tag, order) => {
    const share = high > low ? (Math.log(Math.max(1, tag.bookCount)) - low) / (high - low) : .5
    return { ...tag, order, tier: (1 + Math.round(share * 4)) as Float['tier'] }
  })
})

/** 每枚浮漂高低错开一点，看起来像散在水面上，而不是排成一行行按钮。 */
const drift = [-4, 3, -1, 5, -3, 1, -5, 4, 0, -2, 2, -4]

const limit = computed(() => narrow.value ? 14 : 24)
const hiddenCount = computed(() => Math.max(0, floats.value.length - limit.value))

/** 把大的放中间、小的往两边排，换行后最大的浮漂自然聚在湖心。 */
function centerHeavy(list: Float[]) {
  const row: Float[] = []
  list.forEach((item, index) => { if (index % 2) row.unshift(item); else row.push(item) })
  return row
}

const shown = computed(() => {
  if (needle.value) return floats.value.filter(tag => normalize(tag.name).includes(needle.value))
  if (expanded.value || !hiddenCount.value) return centerHeavy(floats.value)
  const top = floats.value.slice(0, limit.value)
  const active = floats.value.find(tag => tag.name === props.activeTag)
  if (active && !top.includes(active)) top.splice(top.length - 1, 1, active)
  return centerHeavy(top)
})

function select(name: string) {
  search.value = ''
  emit('select', name === props.activeTag ? '' : name)
}

function selectSearch(event: KeyboardEvent) {
  if (event.isComposing || !needle.value) return
  const match = shown.value.find(tag => normalize(tag.name) === needle.value)
    ?? (shown.value.length === 1 ? shown.value[0] : undefined)
  if (match) {
    search.value = ''
    emit('select', match.name)
  }
}

const query = window.matchMedia('(max-width: 600px)')
const updateNarrow = () => { narrow.value = query.matches }
onMounted(() => { updateNarrow(); query.addEventListener('change', updateNarrow) })
onUnmounted(() => query.removeEventListener('change', updateNarrow))
</script>

<template>
  <section class="tag-lake" aria-labelledby="catalog-tag-cloud-heading">
    <header class="tag-lake-top">
      <div class="tag-lake-title">
        <svg class="tag-lake-bobber" viewBox="0 0 24 32" aria-hidden="true">
          <path class="bobber-stem" d="M12 1v6" />
          <path class="bobber-top" d="M12 7c3.6 0 6 3 6 7.2H6C6 10 8.4 7 12 7Z" />
          <path class="bobber-bottom" d="M6 14.2h12c0 4.2-2.6 7.3-6 7.3s-6-3.1-6-7.3Z" />
          <path class="bobber-ripple" d="M1 26.5c3.6-2 7.4-2 11 0s7.4 2 11 0" />
          <path class="bobber-ripple" d="M5 30.5c2.4-1.3 4.6-1.3 7 0s4.6 1.3 7 0" />
        </svg>
        <div>
          <h3 id="catalog-tag-cloud-heading">湖面标签</h3>
          <p class="muted">
            <template v-if="tags.length">浮漂越大，水下的书越多 · 共 {{ floats.length }} 个</template>
            <template v-else>暂时还没有标签</template>
          </p>
        </div>
      </div>
      <div class="tag-lake-controls">
        <label v-if="tags.length" class="tag-lake-search">
          <span class="sr-only">搜索标签</span>
          <svg viewBox="0 0 20 20" aria-hidden="true"><circle cx="8.5" cy="8.5" r="5.5" /><path d="m13 13 4.5 4.5" /></svg>
          <input v-model="search" type="search" placeholder="找个标签" enterkeyhint="go"
            @keydown.enter="selectSearch" @keydown.esc.stop="search = ''" />
        </label>
        <button v-if="activeTag" type="button" class="tag-lake-clear" :aria-label="`清除${activeTag}标签，看全部图书`" @click="select('')">
          <span class="tag-lake-clear-name">{{ activeTag }}</span>
          <span aria-hidden="true">×</span>
        </button>
      </div>
    </header>

    <div v-if="tags.length" class="tag-lake-water">
      <svg class="tag-lake-waves" viewBox="0 0 1200 120" preserveAspectRatio="none" aria-hidden="true">
        <path d="M0 34c100-16 200-16 300 0s200 16 300 0 200-16 300 0 200 16 300 0" />
        <path d="M0 70c80-12 160-12 240 0s160 12 240 0 160-12 240 0 160 12 240 0 160-12 240 0" />
        <path d="M0 104c120-14 240-14 360 0s240 14 360 0 240-14 360 0 120-7 120-7" />
      </svg>

      <ul v-if="shown.length" class="tag-lake-pond" :class="{ 'is-searching': needle }" aria-label="图书标签">
        <li v-for="tag in shown" :key="tag.name" :class="`tier-${tag.tier}`" :style="{ '--i': tag.order, '--lift': `${drift[tag.order % drift.length]}px` }">
          <button
            type="button"
            class="tag-float"
            :aria-pressed="activeTag === tag.name"
            :aria-label="`${tag.name}，${tag.bookCount} 本`"
            @click="select(tag.name)"
          >
            <span class="tag-float-name">{{ tag.name }}</span>
            <span class="tag-float-count" aria-hidden="true">{{ tag.bookCount }}</span>
          </button>
        </li>
      </ul>
      <p v-else class="tag-lake-empty" role="status">这片湖里没有「{{ search.trim() }}」这个标签。</p>

      <button v-if="!needle && hiddenCount" type="button" class="tag-lake-more" :aria-expanded="expanded" @click="expanded = !expanded">
        {{ expanded ? '收起，只看大浮漂' : `展开其余 ${hiddenCount} 个标签` }}
        <svg viewBox="0 0 12 8" aria-hidden="true"><path d="m1 1.5 5 5 5-5" /></svg>
      </button>
    </div>
  </section>
</template>

<style scoped>
.tag-lake {
  margin: 20px 0 26px;
  overflow: hidden;
  border: 1px solid var(--color-rule);
  border-radius: var(--radius-l);
  background: var(--color-surface);
  box-shadow: var(--shadow);
}

/* ---------- 标题和控件 ---------- */
.tag-lake-top {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px 20px;
  padding: 16px 20px 14px;
}
.tag-lake-title { display: flex; align-items: center; gap: 12px; min-width: 0; }
.tag-lake-title h3 { font: 700 1.18rem/1.3 var(--font-display); letter-spacing: .02em; }
.tag-lake-title p { margin-top: 2px; font-size: .84rem; }
.tag-lake-bobber { flex: 0 0 auto; width: 26px; height: 34px; overflow: visible; }
.bobber-stem, .bobber-ripple { fill: none; stroke-linecap: round; }
.bobber-stem { stroke: var(--color-ink-2); stroke-width: 1.6; }
.bobber-top { fill: #e8553f; }
.bobber-bottom { fill: var(--color-surface); stroke: var(--color-ink-2); stroke-width: 1.2; }
.bobber-ripple { stroke: var(--color-accent); stroke-width: 1.5; opacity: .55; }

.tag-lake-controls { display: flex; align-items: center; gap: 8px; min-width: 0; }
.tag-lake-search { position: relative; display: block; }
.tag-lake-search svg {
  position: absolute;
  top: 50%;
  left: 13px;
  width: 15px;
  height: 15px;
  translate: 0 -50%;
  fill: none;
  stroke: var(--color-muted);
  stroke-width: 1.8;
  stroke-linecap: round;
  pointer-events: none;
}
.tag-lake-search input {
  inline-size: clamp(120px, 20vw, 190px);
  min-block-size: 40px;
  padding: 0 14px 0 34px;
  border: 1px solid var(--color-rule);
  border-radius: var(--radius-pill);
  background: var(--color-paper);
  color: var(--color-ink);
  transition: border-color .14s, background-color .14s;
}
.tag-lake-search input::placeholder { color: var(--color-muted); }
.tag-lake-search input:hover { border-color: color-mix(in srgb, var(--color-accent) 50%, var(--color-rule)); }
.tag-lake-search input:focus { border-color: var(--color-accent); outline: none; background: var(--color-surface); }
.tag-lake-search input:focus-visible { outline: 2px solid var(--color-focus); outline-offset: 2px; }

.tag-lake-clear {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  max-inline-size: min(42vw, 200px);
  min-block-size: 40px;
  padding: 0 14px 0 16px;
  border: 1px solid transparent;
  border-radius: var(--radius-pill);
  background: var(--color-sun);
  color: var(--color-sun-ink);
  font-weight: 700;
  transition: background-color .14s;
}
.tag-lake-clear:hover { background: color-mix(in srgb, var(--color-sun) 86%, var(--color-sun-ink)); }
.tag-lake-clear-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

/* ---------- 湖面 ---------- */
.tag-lake-water {
  position: relative;
  isolation: isolate;
  display: flex;
  flex-direction: column;
  justify-content: center;
  min-block-size: 150px;
  padding: 30px clamp(14px, 4vw, 48px) 22px;
  border-top: 1px solid color-mix(in srgb, var(--color-accent) 14%, var(--color-rule));
  background:
    radial-gradient(ellipse 60% 70% at 50% 46%, color-mix(in srgb, var(--color-surface) 70%, transparent), transparent 72%),
    linear-gradient(180deg,
      color-mix(in srgb, var(--color-sky) 9%, var(--color-surface)) 0%,
      color-mix(in srgb, var(--color-sky) 20%, var(--color-paper-2)) 100%);
}
.tag-lake-waves {
  position: absolute;
  inset: auto 0 0;
  z-index: -1;
  width: 100%;
  height: 72%;
  fill: none;
  stroke: color-mix(in srgb, var(--color-accent) 16%, transparent);
  stroke-width: 1.4;
  vector-effect: non-scaling-stroke;
  pointer-events: none;
}
.tag-lake-waves path { vector-effect: non-scaling-stroke; }
.tag-lake-waves path:nth-child(2) { opacity: .75; }
.tag-lake-waves path:nth-child(3) { opacity: .5; }

.tag-lake-pond {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: 16px 12px;
  max-inline-size: 920px;
  margin: 0 auto;
  padding: 0;
  list-style: none;
}
.tag-lake-pond li { position: relative; top: var(--lift, 0); display: flex; padding-bottom: 6px; }
.is-searching li { top: 0; }
/* 浮漂下面的一圈涟漪，悬停时荡开 */
.tag-lake-pond li::after {
  content: "";
  position: absolute;
  left: 12%;
  right: 12%;
  bottom: 0;
  height: 8px;
  z-index: -1;
  border-radius: 50%;
  background: radial-gradient(closest-side, color-mix(in srgb, var(--color-accent) 22%, transparent), transparent);
  transition: transform .3s ease-out, opacity .3s;
  pointer-events: none;
}
.tag-lake-pond li:hover::after { transform: scaleX(1.35); opacity: .9; }

/* ---------- 浮漂（标签按钮） ---------- */
.tag-float {
  --size: 1rem;
  --tint: 0%;
  --edge: 0%;
  display: inline-flex;
  align-items: baseline;
  gap: .4em;
  min-block-size: 36px;
  max-inline-size: min(78vw, 280px);
  padding: .36em .95em .4em;
  border: 1px solid color-mix(in srgb, var(--color-accent) var(--edge), var(--color-rule));
  border-radius: var(--radius-pill);
  background: color-mix(in srgb, var(--color-accent) var(--tint), var(--color-surface));
  color: var(--color-ink-2);
  box-shadow: 0 1px 0 color-mix(in srgb, var(--color-ink) 6%, transparent), 0 6px 14px -8px color-mix(in srgb, var(--color-ink) 35%, transparent);
  font-family: var(--font-body);
  font-size: var(--size);
  font-weight: 600;
  line-height: 1.3;
  white-space: nowrap;
  animation: tag-bob 5.6s ease-in-out infinite;
  animation-delay: calc(var(--i, 0) * -.83s);
  transition: background-color .16s, border-color .16s, color .16s, box-shadow .2s, translate .2s ease-out;
}
.tag-float-name { overflow: hidden; text-overflow: ellipsis; }
.tag-float-count {
  color: var(--color-muted);
  font-family: var(--font-body);
  font-size: max(.68rem, calc(var(--size) * .58));
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  letter-spacing: 0;
}

.tier-1 .tag-float { --size: .88rem; --tint: 0%; --edge: 0%; }
.tier-2 .tag-float { --size: .97rem; --tint: 5%; --edge: 18%; color: var(--color-ink); }
.tier-3 .tag-float { --size: 1.08rem; --tint: 10%; --edge: 30%; color: var(--color-ink); }
.tier-4 .tag-float { --size: 1.28rem; --tint: 17%; --edge: 44%; color: var(--color-ink); font-weight: 700; }
.tier-5 .tag-float {
  --size: 1.52rem;
  --tint: 26%;
  --edge: 60%;
  color: var(--color-ink);
  font-family: var(--font-display);
  font-weight: 750;
  letter-spacing: .02em;
}
.tier-4 .tag-float-count, .tier-5 .tag-float-count { color: var(--color-ink-2); }
.is-searching .tag-float { animation: none; }

.tag-float:hover {
  border-color: var(--color-accent);
  color: var(--color-accent);
  translate: 0 -2px;
  box-shadow: 0 1px 0 color-mix(in srgb, var(--color-ink) 6%, transparent), 0 10px 18px -8px color-mix(in srgb, var(--color-ink) 45%, transparent);
  animation-play-state: paused;
}
.tag-float:focus-visible { outline: 2px solid var(--color-focus); outline-offset: 3px; border-radius: var(--radius-pill); animation-play-state: paused; }
.tag-float[aria-pressed="true"] {
  border-color: transparent;
  background: var(--color-sun);
  color: var(--color-sun-ink);
  box-shadow: 0 0 0 4px color-mix(in srgb, var(--color-sun) 28%, transparent), 0 8px 18px -8px color-mix(in srgb, var(--color-sun-ink) 55%, transparent);
}
.tag-float[aria-pressed="true"] .tag-float-count { color: color-mix(in srgb, var(--color-sun-ink) 72%, transparent); }
li:has(> .tag-float[aria-pressed="true"])::after { background: radial-gradient(closest-side, color-mix(in srgb, var(--color-sun) 45%, transparent), transparent); }

@keyframes tag-bob {
  0%, 100% { transform: translateY(0) rotate(0deg); }
  30% { transform: translateY(-2.5px) rotate(-.6deg); }
  70% { transform: translateY(1.5px) rotate(.5deg); }
}

/* ---------- 展开和空状态 ---------- */
.tag-lake-more {
  display: flex;
  align-items: center;
  gap: 6px;
  min-block-size: 36px;
  margin: 18px auto 0;
  padding: 0 14px;
  border: 0;
  border-radius: var(--radius-pill);
  background: color-mix(in srgb, var(--color-surface) 70%, transparent);
  color: var(--color-accent);
  font-size: .88rem;
  font-weight: 650;
}
.tag-lake-more:hover { background: var(--color-surface); }
.tag-lake-more svg { width: 11px; height: 8px; fill: none; stroke: currentColor; stroke-width: 1.8; stroke-linecap: round; stroke-linejoin: round; transition: rotate .2s; }
.tag-lake-more[aria-expanded="true"] svg { rotate: 180deg; }
.tag-lake-empty { padding: 18px 0 26px; color: var(--color-muted); text-align: center; }

@media (prefers-reduced-motion: reduce) {
  .tag-float { animation: none; transition: background-color .16s, border-color .16s, color .16s; }
  .tag-float:hover { translate: none; }
  .tag-lake-pond li::after { transition: none; }
}

@media (max-width: 600px) {
  .tag-lake { margin-block: 16px 22px; border-radius: var(--radius-m); }
  .tag-lake-top { padding: 14px 14px 12px; }
  .tag-lake-controls { flex: 1 1 100%; }
  .tag-lake-search { flex: 1 1 auto; }
  .tag-lake-search input { inline-size: 100%; }
  .tag-lake-water { padding-block: 22px 16px; }
  .tag-lake-pond { gap: 12px 8px; }
  .tier-4 .tag-float { --size: 1.12rem; }
  .tier-5 .tag-float { --size: 1.26rem; }
}
</style>

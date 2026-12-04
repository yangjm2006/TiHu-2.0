<script setup lang="ts">
// 鹈鹕伙伴卡片：画像、成长进度、配饰柜。自己的鹈鹕可以改名、换配饰。
import { computed, ref } from 'vue'
import PelicanFigure from './PelicanFigure.vue'
import {
  accessories, defaultPelicanName, nextStage, pelicanNameLimit, stageOf, unlocked, wear,
  type Accessory, type AccessoryKey, type Pelican,
} from '../models/pelican'
import { savePelican } from '../services/pelican'
import { requestError } from '../services/request'

const props = defineProps<{ pelican: Pelican; editable?: boolean; owner?: string }>()
const emit = defineEmits<{ change: [pelican: Pelican] }>()

const stage = computed(() => stageOf(props.pelican.stats))
const next = computed(() => nextStage(props.pelican.stats))
const name = computed(() => props.pelican.name || defaultPelicanName)
const egg = computed(() => stage.value.key === 'EGG')
const unlockedCount = computed(() => accessories.filter(item => unlocked(item, props.pelican.stats)).length)
const progress = computed(() => {
  const read = props.pelican.stats.booksRead
  if (!next.value) return 1
  return (read - stage.value.from) / (next.value.from - stage.value.from)
})

const stats = computed(() => [
  { label: '读过', value: props.pelican.stats.booksRead, unit: '本' },
  { label: '书评', value: props.pelican.stats.reviews, unit: '条' },
  { label: '公开书单', value: props.pelican.stats.publicLists, unit: '个' },
  { label: '读过的标签', value: props.pelican.stats.tagKinds, unit: '种' },
  { label: '夜读', value: props.pelican.stats.nightReads, unit: '本' },
])

const pending = ref(false)
const error = ref('')
const notice = ref('')
const renaming = ref(false)
const draftName = ref('')
const nameInput = ref<HTMLInputElement>()

async function save(change: { name: string | null; wearing: AccessoryKey[] }, success: string) {
  if (pending.value) return
  pending.value = true
  error.value = ''
  notice.value = ''
  try {
    emit('change', await savePelican(change))
    notice.value = success
  } catch (cause) {
    error.value = requestError(cause)
  } finally {
    pending.value = false
  }
}

function toggle(accessory: Accessory) {
  const wearing = props.pelican.wearing.includes(accessory.key)
    ? props.pelican.wearing.filter(key => key !== accessory.key)
    : wear(props.pelican.wearing, accessory.key)
  void save({ name: props.pelican.name, wearing },
    wearing.includes(accessory.key) ? `${name.value}戴上了${accessory.name}。` : `${name.value}摘下了${accessory.name}。`)
}

function startRename() {
  draftName.value = props.pelican.name ?? ''
  renaming.value = true
  notice.value = ''
  setTimeout(() => nameInput.value?.focus())
}

async function rename() {
  const value = draftName.value.trim()
  if (Array.from(value).length > pelicanNameLimit) {
    error.value = `名字最多 ${pelicanNameLimit} 个字。`
    return
  }
  await save({ name: value || null, wearing: props.pelican.wearing }, value ? `它现在叫「${value}」了。` : '名字改回了「小鹈」。')
  if (!error.value) renaming.value = false
}

function wornBy(key: AccessoryKey) {
  return props.pelican.wearing.includes(key)
}

function count(accessory: Accessory) {
  return Math.min(props.pelican.stats[accessory.stat], accessory.need)
}

// 配饰柜里的小图标，24×24
const icons: Record<AccessoryKey, string> = {
  scarf: 'M4 8 Q12 4 20 8 L20 12 Q12 8 4 12 Z M13 10 L15 21 L11 20 L10 10 Z',
  glasses: 'M3 12 a4 4 0 1 0 8 0 a4 4 0 1 0 -8 0 M13 12 a4 4 0 1 0 8 0 a4 4 0 1 0 -8 0 M11 12 h2',
  hat: 'M6 14 Q6 6 12 6 Q18 6 18 14 Z M2 15 Q12 12 22 15 Q12 19 2 15 Z',
  lantern: 'M12 2 V5 M8 5 H16 M7 7 Q7 5 9 5 H15 Q17 5 17 7 V17 Q17 19 15 19 H9 Q7 19 7 17 Z M8 21 H16',
  feather: 'M5 20 Q8 8 19 4 Q18 14 7 18 Z M5 20 L13 10',
  satchel: 'M6 9 H18 Q20 9 20 11 V18 Q20 20 18 20 H6 Q4 20 4 18 V11 Q4 9 6 9 Z M9 9 Q9 4 12 4 Q15 4 15 9 M4 13 H20',
  crown: 'M3 17 Q12 11 21 17 M6 14 V8 M10 12 V6 M14 12 V6 M18 14 V8',
}
</script>

<template>
  <section class="pelican-card form-panel" aria-labelledby="pelican-title">
    <div class="pelican-portrait">
      <PelicanFigure :stage="stage.key" :wearing="pelican.wearing" />
    </div>

    <div class="pelican-info">
      <p class="eyebrow">{{ owner ? `${owner}的鹈鹕伙伴` : '鹈鹕伙伴' }}</p>
      <div class="pelican-name-row">
        <h2 v-if="!renaming" id="pelican-title">{{ name }}<small>{{ stage.label }}</small></h2>
        <form v-else class="pelican-rename" @submit.prevent="rename">
          <label class="sr-only" for="pelican-name">给鹈鹕起个名字</label>
          <input id="pelican-name" ref="nameInput" v-model="draftName" :maxlength="pelicanNameLimit * 2"
            :placeholder="defaultPelicanName" :disabled="pending" @keydown.escape="renaming = false" />
          <button class="primary-button" :disabled="pending">保存</button>
          <button type="button" class="text-button" :disabled="pending" @click="renaming = false">取消</button>
          <h2 id="pelican-title" class="sr-only">{{ name }}</h2>
        </form>
        <button v-if="editable && !renaming" type="button" class="text-button" :disabled="pending" @click="startRename">改名</button>
      </div>
      <p class="description">{{ stage.line }}</p>

      <div class="pelican-growth">
        <div class="pelican-growth-bar" aria-hidden="true"><span :style="{ width: `${Math.round(progress * 100)}%` }"></span></div>
        <p class="muted">
          <template v-if="next">再读 {{ next.from - pelican.stats.booksRead }} 本，{{ egg ? '就能破壳' : `长成${next.label}` }}。</template>
          <template v-else>已经是湖上最老练的鹈鹕了。</template>
        </p>
      </div>

      <dl class="pelican-stats">
        <div v-for="item in stats" :key="item.label">
          <dt>{{ item.label }}</dt>
          <dd><strong>{{ item.value }}</strong> {{ item.unit }}</dd>
        </div>
      </dl>
    </div>

    <div class="pelican-wardrobe">
      <h3>配饰柜 <span class="muted">已解锁 {{ unlockedCount }} / {{ accessories.length }}</span></h3>
      <p v-if="egg" class="muted pelican-wardrobe-note">还是一枚蛋，破壳以后才能戴上配饰。</p>
      <p v-else-if="editable" class="muted pelican-wardrobe-note">点一下已解锁的配饰就能戴上或摘下，同一个部位一次戴一件。</p>
      <ul>
        <li v-for="accessory in accessories" :key="accessory.key">
          <button v-if="editable && !egg && unlocked(accessory, pelican.stats)" type="button" class="accessory-tile"
            :aria-pressed="wornBy(accessory.key)" :disabled="pending" @click="toggle(accessory)">
            <svg viewBox="0 0 24 24" aria-hidden="true"><path :d="icons[accessory.key]" /></svg>
            <span class="accessory-name">{{ accessory.name }}</span>
            <span class="accessory-state">{{ wornBy(accessory.key) ? '戴着' : '戴上' }}</span>
          </button>
          <div v-else class="accessory-tile" :data-locked="!unlocked(accessory, pelican.stats)">
            <svg viewBox="0 0 24 24" aria-hidden="true"><path :d="icons[accessory.key]" /></svg>
            <span class="accessory-name">{{ accessory.name }}</span>
            <span v-if="!unlocked(accessory, pelican.stats)" class="accessory-state">
              {{ accessory.goal }}<template v-if="accessory.need > 1">（{{ count(accessory) }}/{{ accessory.need }}）</template>
            </span>
            <span v-else class="accessory-state">{{ wornBy(accessory.key) ? '戴着' : '已解锁' }}</span>
          </div>
        </li>
      </ul>
      <p v-if="notice" class="feedback" role="status">{{ notice }}</p>
      <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    </div>
  </section>
</template>

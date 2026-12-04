<script setup lang="ts">
// 湖畔成就徽章墙：挨着鹈鹕伙伴。自己看得到全部徽章和进度，别人只看到已经得到的。
import { computed, ref, shallowRef, watch } from 'vue'
import { badgeGroups, badges, type BadgeGroup, type BadgeInfo, type BadgeState, type BadgeWall } from '../models/badge'
import { fetchBadges, markBadgesSeen } from '../services/badge'
import { requestError } from '../services/request'

const props = defineProps<{ userId: string; own?: boolean; owner?: string }>()
const wall = shallowRef<BadgeWall>()
const error = ref('')
const retry = ref(0)

watch([() => props.userId, retry], async ([userId], _, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  wall.value = undefined
  error.value = ''
  try {
    const result = await fetchBadges(userId, controller.signal)
    if (controller.signal.aborted) return
    wall.value = result
    // 这次还显示「新」，下次再来就不显示了
    if (props.own && result.badges.some(item => item.fresh)) void markBadgesSeen().catch(() => undefined)
  } catch (cause) {
    if (!controller.signal.aborted) error.value = requestError(cause)
  }
}, { immediate: true })

interface Tile { info: BadgeInfo; state: BadgeState }

const tiles = computed<Tile[]>(() => {
  const states = new Map(wall.value?.badges.map(item => [item.key, item]))
  return badges.flatMap(info => {
    const state = states.get(info.key)
    return state && (props.own || state.earned) ? [{ info, state }] : []
  })
})
const earned = computed(() => wall.value?.badges.filter(item => item.earned).length ?? 0)
const groups = computed(() => (Object.keys(badgeGroups) as BadgeGroup[])
  .map(group => ({ group, label: badgeGroups[group], tiles: tiles.value.filter(tile => tile.info.group === group) }))
  .filter(item => item.tiles.length))

function earnedOn(value: string | null) {
  if (!value) return ''
  const [, month, day] = value.slice(0, 10).split('-')
  return `${Number(month)} 月 ${Number(day)} 日得到`
}
</script>

<template>
  <section v-if="wall" class="badge-wall form-panel" aria-labelledby="badge-wall-title">
    <div class="badge-wall-heading">
      <p class="eyebrow">{{ owner ? `${owner}的湖畔徽章` : '湖畔成就徽章' }}</p>
      <h2 id="badge-wall-title">
        已得 {{ earned }} 枚<small v-if="own">共 {{ badges.length }} 枚</small>
      </h2>
      <p class="muted">
        <template v-if="own">配饰跟着鹈鹕长大，徽章记下你读书的节奏、时辰和在湖边的往来。得到了就不会收回。</template>
        <template v-else-if="!earned">还没有徽章，正在湖边慢慢攒。</template>
        <template v-else>挂在湖边小屋墙上的几枚圆章。</template>
      </p>
    </div>

    <div v-for="item in groups" :key="item.group" class="badge-group">
      <h3>{{ item.label }}</h3>
      <ul>
        <li v-for="{ info, state } in item.tiles" :key="info.key" class="badge-tile"
          :data-earned="state.earned" :data-fresh="state.fresh" :data-tone="info.tone">
          <svg class="badge-medal" viewBox="0 0 48 48" aria-hidden="true">
            <circle class="badge-medal-rope" cx="24" cy="24" r="22" />
            <circle class="badge-medal-face" cx="24" cy="24" r="17.5" />
            <path class="badge-medal-icon" :d="info.icon" transform="translate(12 12)" />
          </svg>
          <div class="badge-text">
            <p class="badge-name">
              {{ info.name }}<span v-if="state.fresh" class="badge-new">新</span>
              <span class="sr-only">{{ state.earned ? '（已得到）' : '（未得到）' }}</span>
            </p>
            <p class="badge-goal">{{ state.earned ? info.line : info.goal }}</p>
            <p v-if="state.earned" class="badge-meta">{{ earnedOn(state.earnedAt) }} · {{ info.goal }}</p>
            <div v-else class="badge-progress">
              <span class="badge-progress-bar" aria-hidden="true"><span :style="{ width: `${Math.round(state.progress / state.need * 100)}%` }"></span></span>
              <span class="badge-meta">{{ state.progress }}/{{ state.need }}</span>
            </div>
          </div>
        </li>
      </ul>
    </div>
  </section>
  <div v-else-if="error" class="state-panel pelican-state">
    <p role="alert">徽章墙暂时没挂起来：{{ error }}</p>
    <button class="secondary-button" type="button" @click="retry++">再试一次</button>
  </div>
</template>

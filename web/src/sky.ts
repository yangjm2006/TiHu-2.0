import { computed, ref, watchEffect } from 'vue'
import { nightFishing } from './theme'

/** 湖面的天色，跟着读者本地时间走。 */
export type SkyPhase = 'dawn' | 'day' | 'dusk' | 'night'

export const skyLabels: Record<SkyPhase, string> = {
  dawn: '清晨',
  day: '白天',
  dusk: '黄昏',
  night: '夜里',
}

export const skyLines: Record<SkyPhase, string> = {
  dawn: '晨雾还没散，湖面静悄悄的。',
  day: '天光正好，鹈鹕在湖上巡游。',
  dusk: '晚霞落进湖里，鱼群往岸边游。',
  night: '星星出来了，芦苇里有萤火。',
}

/** 5–7 点清晨，7–17 点白天，17–19 点黄昏，其余是夜里。 */
export function phaseAt(date: Date): SkyPhase {
  const hour = date.getHours()
  if (hour >= 5 && hour < 7) return 'dawn'
  if (hour >= 7 && hour < 17) return 'day'
  if (hour >= 17 && hour < 19) return 'dusk'
  return 'night'
}

const now = ref(new Date())

/** 夜钓时保持夜色，平时随本地时间变化。 */
export const skyPhase = computed<SkyPhase>(() => nightFishing.value ? 'night' : phaseAt(now.value))

// 每分钟对一次表；切回标签页时也立刻对一次。
function tick() { now.value = new Date() }
setInterval(tick, 60_000)
document.addEventListener('visibilitychange', () => { if (!document.hidden) tick() })

watchEffect(() => { document.documentElement.dataset.sky = skyPhase.value })

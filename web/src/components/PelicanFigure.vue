<script setup lang="ts">
// 鹈鹕伙伴的画像：按成长阶段换身形，戴上已解锁的配饰。漂在一小片湖水上，背景跟着湖面天色走。
import { computed } from 'vue'
import type { AccessoryKey, StageKey } from '../models/pelican'

const props = defineProps<{ stage: StageKey; wearing: AccessoryKey[] }>()

interface Shape {
  bx: number; by: number; rx: number; ry: number
  hx: number; hy: number; hr: number
  beak: number; neck: number; pouch: number
}

// 身体中心 (bx, by)、头部中心 (hx, hy) 和半径 hr、喙长、脖子粗细、喉囊下垂
const shapes: Record<Exclude<StageKey, 'EGG'>, Shape> = {
  CHICK: { bx: 104, by: 148, rx: 36, ry: 26, hx: 136, hy: 112, hr: 21, beak: 22, neck: 20, pouch: 5 },
  JUVENILE: { bx: 100, by: 146, rx: 47, ry: 27, hx: 146, hy: 88, hr: 16, beak: 44, neck: 15, pouch: 9 },
  ADULT: { bx: 98, by: 145, rx: 55, ry: 29, hx: 152, hy: 70, hr: 15, beak: 60, neck: 14, pouch: 13 },
  ELDER: { bx: 98, by: 145, rx: 57, ry: 30, hx: 154, hy: 66, hr: 15.5, beak: 62, neck: 14.5, pouch: 14 },
}

const egg = computed(() => props.stage === 'EGG')
const s = computed(() => shapes[props.stage === 'EGG' ? 'CHICK' : props.stage])
const has = (key: AccessoryKey) => !egg.value && props.wearing.includes(key)

const n = (value: number) => Math.round(value * 10) / 10

const parts = computed(() => {
  const { bx, by, rx, ry, hx, hy, hr, beak, neck, pouch } = s.value
  // 脖子从身体前上方弯到头底下
  const nx1 = bx + rx * 0.5, ny1 = by - ry * 0.55
  const nx2 = hx - hr * 0.25, ny2 = hy + hr * 0.7
  const neckPath = `M${n(nx1)} ${n(ny1)} Q${n(nx1 + 10)} ${n((ny1 + ny2) / 2 + 6)} ${n(nx2)} ${n(ny2)}`
  // 围巾落在脖子靠上的位置
  const t = 0.62
  const sx = (1 - t) ** 2 * nx1 + 2 * (1 - t) * t * (nx1 + 10) + t ** 2 * nx2
  const sy = (1 - t) ** 2 * ny1 + 2 * (1 - t) * t * ((ny1 + ny2) / 2 + 6) + t ** 2 * ny2

  const bx0 = hx + hr * 0.62, by0 = hy - hr * 0.28
  const tipX = bx0 + beak, tipY = hy + hr * 0.12
  const upperBeak = `M${n(bx0)} ${n(by0)} L${n(tipX)} ${n(tipY - 1.5)} Q${n(tipX + 3.5)} ${n(tipY)} ${n(tipX - 1)} ${n(tipY + 2.2)} L${n(bx0)} ${n(by0 + hr * 0.34)} Z`
  const pouchPath = `M${n(bx0)} ${n(by0 + hr * 0.34)} L${n(tipX - 3)} ${n(tipY + 2)} Q${n(bx0 + beak * 0.45)} ${n(tipY + 2 + pouch)} ${n(hx + hr * 0.1)} ${n(hy + hr * 0.85)} Z`

  const wing = `M${n(bx - rx * 0.7)} ${n(by - ry * 0.35)} Q${n(bx - rx * 0.1)} ${n(by - ry * 1.05)} ${n(bx + rx * 0.5)} ${n(by - ry * 0.4)} Q${n(bx + rx * 0.1)} ${n(by + ry * 0.35)} ${n(bx - rx * 0.55)} ${n(by + ry * 0.15)} Z`
  const wingTip = `M${n(bx - rx * 0.7)} ${n(by - ry * 0.35)} Q${n(bx - rx * 0.55)} ${n(by - ry * 0.05)} ${n(bx - rx * 0.55)} ${n(by + ry * 0.15)} L${n(bx - rx * 0.95)} ${n(by - ry * 0.05)} Z`
  const tail = `M${n(bx - rx + 6)} ${n(by - 6)} L${n(bx - rx - 12)} ${n(by - 16)} L${n(bx - rx + 2)} ${n(by + 6)} Z`

  return {
    neckPath, sx: n(sx), sy: n(sy), tipX: n(tipX), tipY: n(tipY), upperBeak, pouchPath, wing, wingTip, tail,
    eyeX: n(hx + hr * 0.28), eyeY: n(hy - hr * 0.22),
    tailX: n(bx - rx + 2), tailY: n(by - 6),
  }
})

const eyeR = computed(() => props.stage === 'CHICK' ? 3.4 : 2.4)
// 围巾横着绕在脖子上，略微前倾
const tilt = computed(() => props.stage === 'CHICK' ? -6 : -14)
</script>

<template>
  <svg class="pelican-figure" :data-stage="stage" viewBox="0 0 240 196" aria-hidden="true">
    <!-- 湖水 -->
    <path class="pf-water-back" d="M0 160 Q30 155 60 160 T120 160 T180 160 T240 160 V196 H0 Z" />

    <g v-if="egg" class="pf-egg">
      <path class="pf-nest" d="M76 160 Q120 178 164 160 Q156 150 140 152 Q120 146 100 152 Q84 150 76 160 Z" />
      <g class="pf-egg-shell">
        <ellipse cx="120" cy="128" rx="27" ry="34" />
        <circle class="pf-speck" cx="110" cy="116" r="3" />
        <circle class="pf-speck" cx="129" cy="132" r="2.4" />
        <circle class="pf-speck" cx="116" cy="142" r="1.8" />
        <circle class="pf-speck" cx="133" cy="110" r="1.6" />
        <path class="pf-egg-shine" d="M106 104 Q110 96 118 95" />
      </g>
      <path class="pf-reed-stroke" d="M80 160 L72 146 M86 158 L84 144 M158 160 L168 147 M152 158 L156 144" />
    </g>

    <g v-else class="pf-bird">
      <!-- 彩色尾羽（在身体后面） -->
      <g v-if="has('feather')" class="pf-feather">
        <path :d="`M${parts.tailX} ${parts.tailY} Q${parts.tailX - 20} ${parts.tailY - 30} ${parts.tailX - 30} ${parts.tailY - 44}`" stroke="#f48fb1" />
        <path :d="`M${parts.tailX} ${parts.tailY} Q${parts.tailX - 26} ${parts.tailY - 18} ${parts.tailX - 42} ${parts.tailY - 26}`" stroke="#5ec8ff" />
        <path :d="`M${parts.tailX} ${parts.tailY} Q${parts.tailX - 28} ${parts.tailY - 4} ${parts.tailX - 44} ${parts.tailY - 6}`" stroke="#fad03e" />
      </g>
      <path class="pf-body pf-tail" :d="parts.tail" />
      <path class="pf-neck-line" :d="parts.neckPath" :stroke-width="s.neck + 3" />
      <ellipse class="pf-body" :cx="s.bx" :cy="s.by" :rx="s.rx" :ry="s.ry" />
      <path class="pf-neck" :d="parts.neckPath" :stroke-width="s.neck" />
      <path class="pf-wing" :d="parts.wing" />
      <path class="pf-wing-tip" :d="parts.wingTip" />

      <!-- 小书包：背带斜挎在胸前 -->
      <g v-if="has('satchel')" class="pf-satchel">
        <path class="pf-strap" :d="`M${s.bx + s.rx * 0.48} ${s.by - s.ry * 0.62} Q${s.bx + s.rx * 0.1} ${s.by - s.ry * 0.2} ${s.bx - s.rx * 0.05} ${s.by + s.ry * 0.05}`" />
        <rect :x="s.bx - s.rx * 0.28" :y="s.by - s.ry * 0.05" :width="s.rx * 0.5" :height="s.ry * 0.62" rx="4" />
        <path class="pf-satchel-flap" :d="`M${s.bx - s.rx * 0.28} ${s.by - s.ry * 0.05} H${s.bx + s.rx * 0.22} V${s.by + s.ry * 0.2} Q${s.bx - s.rx * 0.03} ${s.by + s.ry * 0.34} ${s.bx - s.rx * 0.28} ${s.by + s.ry * 0.2} Z`" />
        <rect class="pf-satchel-book" :x="s.bx - s.rx * 0.2" :y="s.by - s.ry * 0.32" :width="s.rx * 0.13" :height="s.ry * 0.32" rx="1" />
      </g>

      <!-- 冠羽：长老才有 -->
      <path v-if="stage === 'ELDER'" class="pf-crest"
        :d="`M${s.hx - s.hr * 0.6} ${s.hy - s.hr * 0.6} Q${s.hx - s.hr * 1.8} ${s.hy - s.hr * 1.2} ${s.hx - s.hr * 2.3} ${s.hy - s.hr * 0.4} Q${s.hx - s.hr * 1.5} ${s.hy - s.hr * 0.55} ${s.hx - s.hr * 0.8} ${s.hy}`" />
      <circle class="pf-body pf-head" :cx="s.hx" :cy="s.hy" :r="s.hr" />
      <path v-if="stage === 'CHICK'" class="pf-tuft"
        :d="`M${s.hx - 4} ${s.hy - s.hr + 1} q-2 -9 3 -12 M${s.hx + 1} ${s.hy - s.hr} q1 -8 7 -9 M${s.hx - 9} ${s.hy - s.hr + 3} q-5 -6 -3 -11`" />

      <path class="pf-pouch" :d="parts.pouchPath" />
      <path class="pf-beak" :d="parts.upperBeak" />

      <g class="pf-eye">
        <circle :cx="parts.eyeX" :cy="parts.eyeY" :r="eyeR" />
        <circle class="pf-eye-shine" :cx="parts.eyeX + eyeR * 0.35" :cy="parts.eyeY - eyeR * 0.35" :r="eyeR * 0.35" />
      </g>
      <path v-if="stage === 'CHICK'" class="pf-blush" :d="`M${s.hx + s.hr * 0.05} ${s.hy + s.hr * 0.3} h6`" />

      <!-- 湖蓝围巾 -->
      <g v-if="has('scarf')" class="pf-scarf">
        <rect :x="parts.sx - s.neck / 2 - 4" :y="parts.sy - 5" :width="s.neck + 8" height="10" rx="5"
          :transform="`rotate(${tilt} ${parts.sx} ${parts.sy})`" />
        <path class="pf-scarf-tail" :d="`M${parts.sx - s.neck / 2} ${parts.sy + 1} q-4 12 -12 20 l9 -1 q2 -10 7 -17 Z`" />
        <path class="pf-scarf-stripe" :d="`M${parts.sx - 6} ${parts.sy - 2} l3 6 M${parts.sx + 2} ${parts.sy - 4} l3 6`"
          :transform="`rotate(${tilt} ${parts.sx} ${parts.sy})`" />
      </g>

      <!-- 圆框眼镜 -->
      <g v-if="has('glasses')" class="pf-glasses">
        <circle :cx="parts.eyeX" :cy="parts.eyeY" :r="s.hr * 0.42" />
        <path :d="`M${parts.eyeX - s.hr * 0.42} ${parts.eyeY} L${s.hx - s.hr * 0.75} ${s.hy - s.hr * 0.05}`" />
      </g>

      <!-- 渔夫帽 -->
      <g v-if="has('hat')" class="pf-hat">
        <path :d="`M${s.hx - s.hr * 0.78} ${s.hy - s.hr * 0.6} Q${s.hx - s.hr * 0.7} ${s.hy - s.hr * 1.5} ${s.hx} ${s.hy - s.hr * 1.5} Q${s.hx + s.hr * 0.7} ${s.hy - s.hr * 1.5} ${s.hx + s.hr * 0.78} ${s.hy - s.hr * 0.6} Z`" />
        <path class="pf-hat-band" :d="`M${s.hx - s.hr * 0.76} ${s.hy - s.hr * 0.82} H${s.hx + s.hr * 0.76}`" />
        <ellipse class="pf-hat-brim" :cx="s.hx" :cy="s.hy - s.hr * 0.6" :rx="s.hr * 1.3" :ry="s.hr * 0.26" />
      </g>

      <!-- 芦苇花冠 -->
      <g v-if="has('crown')" class="pf-crown">
        <path class="pf-crown-ring" :d="`M${s.hx - s.hr * 0.95} ${s.hy - s.hr * 0.45} Q${s.hx} ${s.hy - s.hr * 1.35} ${s.hx + s.hr * 0.95} ${s.hy - s.hr * 0.45}`" />
        <ellipse v-for="i in 5" :key="i" class="pf-crown-flower"
          :cx="s.hx + Math.cos(Math.PI * (1.1 + i * 0.16)) * s.hr * 1.02"
          :cy="s.hy - s.hr * 0.2 + Math.sin(Math.PI * (1.1 + i * 0.16)) * s.hr * 1.02"
          rx="2.6" ry="5"
          :transform="`rotate(${-90 + (i - 3) * 26} ${s.hx + Math.cos(Math.PI * (1.1 + i * 0.16)) * s.hr * 1.02} ${s.hy - s.hr * 0.2 + Math.sin(Math.PI * (1.1 + i * 0.16)) * s.hr * 1.02})`" />
      </g>

      <!-- 夜读灯笼：挂在喙尖上 -->
      <g v-if="has('lantern')" class="pf-lantern">
        <circle class="pf-lantern-glow" :cx="parts.tipX - 6" :cy="parts.tipY + 24" r="16" />
        <path class="pf-lantern-string" :d="`M${parts.tipX - 6} ${parts.tipY + 2} V${parts.tipY + 17}`" />
        <rect :x="parts.tipX - 12" :y="parts.tipY + 17" width="12" height="15" rx="4" />
        <path class="pf-lantern-cap" :d="`M${parts.tipX - 11} ${parts.tipY + 17} H${parts.tipX - 1} M${parts.tipX - 11} ${parts.tipY + 32} H${parts.tipX - 1}`" />
      </g>
    </g>

    <!-- 前景的水，盖住身体下半截 -->
    <path class="pf-water" d="M0 166 Q30 161 60 166 T120 166 T180 166 T240 166 V196 H0 Z" />
    <path class="pf-ripple" d="M70 176 h26 M140 182 h34 M30 186 h18" />
  </svg>
</template>

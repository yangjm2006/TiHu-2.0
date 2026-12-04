<script setup lang="ts">
// 纯装饰的湖畔场景：远岸、三层缓慢漂移的水波、摇曳的芦苇、偶尔跃出水面的小鱼和一只飞过的鹈鹕。
// 天色跟着 <html data-sky> 变：清晨有晨雾，白天有云，黄昏湖面映着晚霞，夜里有星星和萤火；
// 夜钓模式（<html data-reading="night-fishing">）湖上多一条挂着灯笼的小船。
// 全部用 CSS 动画驱动，prefers-reduced-motion 时静止（见 styles/index.scss 的 .lake 部分）。
import { ref, useId } from 'vue'
import FishGlyph from './FishGlyph.vue'
import { randomFishKind } from '../models/fish'
import { seeded } from '../models/lake'

withDefaults(defineProps<{ compact?: boolean }>(), { compact: false })

const waves = [
  'M0 70 Q60 63 120 70 T240 70 T360 70 T480 70 T600 70 T720 70 T840 70 T960 70 T1080 70 T1200 70 T1320 70 T1440 70 T1560 70 T1680 70 T1800 70 T1920 70 T2040 70 T2160 70 T2280 70 T2400 70 T2520 70 T2640 70 T2760 70 T2880 70 V200 H0 Z',
  'M0 96 Q45 90 90 96 T180 96 T270 96 T360 96 T450 96 T540 96 T630 96 T720 96 T810 96 T900 96 T990 96 T1080 96 T1170 96 T1260 96 T1350 96 T1440 96 T1530 96 T1620 96 T1710 96 T1800 96 T1890 96 T1980 96 T2070 96 T2160 96 T2250 96 T2340 96 T2430 96 T2520 96 T2610 96 T2700 96 T2790 96 T2880 96 V200 H0 Z',
  'M0 124 Q80 119 160 124 T320 124 T480 124 T640 124 T800 124 T960 124 T1120 124 T1280 124 T1440 124 T1600 124 T1760 124 T1920 124 T2080 124 T2240 124 T2400 124 T2560 124 T2720 124 T2880 124 V200 H0 Z',
]

// 芦苇：x 位置、高度、倾角，左右两丛
// 两条跃出水面的小鱼各挑一种造型；每跳完一次（动画循环到鱼隐身的那段）换一种，湖里看起来鱼种很多。
const jumpA = ref(randomFishKind())
const jumpB = ref(randomFishKind(jumpA.value))

const reeds = [
  { x: 40, h: 120, tilt: -4 }, { x: 58, h: 150, tilt: 2 }, { x: 74, h: 104, tilt: 6 }, { x: 92, h: 136, tilt: -2 },
  { x: 112, h: 92, tilt: 5 }, { x: 1330, h: 112, tilt: -5 }, { x: 1348, h: 146, tilt: 1 }, { x: 1368, h: 126, tilt: 4 },
  { x: 1386, h: 98, tilt: -3 }, { x: 1404, h: 132, tilt: 3 },
]

// 星星：位置固定（按序号散列），大小和闪烁节奏各不相同。天空画布 1440×900，底边贴着湖面。
const stars = Array.from({ length: 70 }, (_, i) => ({
  x: Math.round(seeded('star', i) * 1440),
  y: Math.round(seeded('star', i + 100) ** 1.4 * 860),
  r: (0.7 + seeded('star', i + 200) * 1.3).toFixed(2),
  delay: `${(-seeded('star', i + 300) * 6).toFixed(2)}s`,
  duration: `${(3 + seeded('star', i + 400) * 4).toFixed(2)}s`,
}))

// 萤火虫：大多聚在两丛芦苇附近，少数飘在湖面上。
const fireflies = Array.from({ length: 16 }, (_, i) => {
  const side = i % 3
  const x = side === 0 ? 20 + seeded('fly', i) * 140 : side === 1 ? 1300 + seeded('fly', i) * 130 : 260 + seeded('fly', i) * 900
  return {
    x: Math.round(x),
    y: Math.round(50 + seeded('fly', i + 50) * 110),
    style: {
      '--dx': `${Math.round((seeded('fly', i + 80) - 0.5) * 60)}px`,
      '--dy': `${Math.round((seeded('fly', i + 90) - 0.5) * 36)}px`,
      animationDelay: `${(-seeded('fly', i + 120) * 8).toFixed(2)}s, ${(-seeded('fly', i + 130) * 3).toFixed(2)}s`,
      animationDuration: `${(7 + seeded('fly', i + 140) * 6).toFixed(2)}s, ${(2.2 + seeded('fly', i + 150) * 2.4).toFixed(2)}s`,
    },
  }
})

const lanternGlow = `lantern-glow-${useId()}`

const cloud = 'M18 34 C4 34 0 20 12 16 C12 6 26 2 34 10 C40 0 60 0 64 14 C76 12 84 22 78 30 C78 34 72 34 70 34 Z'
</script>

<template>
  <div class="lake" :class="{ 'lake--compact': compact }" aria-hidden="true">
    <!-- 天空：星星和云，画在湖面上方 -->
    <div class="lake-sky">
      <svg class="lake-stars" viewBox="0 0 1440 900" preserveAspectRatio="xMidYMax slice">
        <circle v-for="(star, i) in stars" :key="i" :cx="star.x" :cy="star.y" :r="star.r"
          :style="{ animationDelay: star.delay, animationDuration: star.duration }" />
      </svg>
      <svg v-for="n in 3" :key="n" class="lake-cloud" :class="`lake-cloud--${n}`" viewBox="0 0 84 36"><path :d="cloud" /></svg>
    </div>

    <!-- 远岸 -->
    <svg class="lake-shore" viewBox="0 0 1440 200" preserveAspectRatio="none">
      <path d="M0 74 C160 46 300 58 420 66 C560 76 640 40 820 44 C980 48 1060 70 1200 62 C1300 56 1380 50 1440 56 V200 H0 Z" />
    </svg>

    <!-- 飞过的鹈鹕 -->
    <div class="lake-pelican">
      <svg viewBox="0 0 120 44">
        <path class="lake-pelican-wing lake-pelican-wing--back" d="M54 22 Q44 4 22 1 Q36 12 44 24 Z" />
        <ellipse cx="58" cy="26" rx="22" ry="7.5" />
        <path d="M36 25 L26 28 L36 30 Z" />
        <circle cx="82" cy="20" r="5.2" />
        <path class="lake-pelican-beak" d="M86 18.5 L113 22.5 L111 24.6 L87 23 Z" />
        <path class="lake-pelican-pouch" d="M87 23 L111 24.6 C104 30 94 30 88 26.5 Z" />
        <path class="lake-pelican-wing lake-pelican-wing--front" d="M60 24 Q52 -2 28 -4 Q44 10 50 26 Z" />
      </svg>
    </div>

    <!-- 三层水波，宽度 200%，向左平移一半即无缝循环 -->
    <div v-for="(d, i) in waves" :key="i" class="lake-wave" :class="`lake-wave--${i + 1}`">
      <svg viewBox="0 0 2880 200" preserveAspectRatio="none"><path :d="d" /></svg>
    </div>

    <!-- 日出、晚霞或月亮在水里的倒影 -->
    <div class="lake-glow"></div>

    <!-- 晨雾 -->
    <div class="lake-mist lake-mist--1"></div>
    <div class="lake-mist lake-mist--2"></div>
    <div class="lake-mist lake-mist--3"></div>

    <!-- 芦苇、小鱼、萤火和夜钓小船 -->
    <svg class="lake-front" viewBox="0 0 1440 200" preserveAspectRatio="xMidYMax slice">
      <g v-for="(reed, i) in reeds" :key="i" class="lake-reed"
        :style="{ transformOrigin: `${reed.x}px 200px`, animationDelay: `${-i * 0.7}s` }">
        <path :d="`M${reed.x} 200 Q${reed.x + reed.tilt} ${200 - reed.h / 2} ${reed.x + reed.tilt * 2} ${200 - reed.h}`" />
        <rect :x="reed.x + reed.tilt * 2 - 3" :y="200 - reed.h - 4" width="6" height="22" rx="3" />
        <path class="lake-reed-leaf" :d="`M${reed.x} 190 Q${reed.x - 14} ${170 - reed.h / 4} ${reed.x - 22} ${160 - reed.h / 3}`" />
      </g>
      <!-- 小鱼朝右跃出（见 index.scss 的 fish-jump-a/b）。鱼的造型头朝左，这里水平翻转并缩成约 25 长，
           让鱼头落在 +x 一端、尾巴在原点一侧，和原来的跃鱼一样大。 -->
      <g class="lake-fish-jump lake-fish-jump--a" @animationiteration="jumpA = randomFishKind(jumpA)">
        <g class="lake-fish" transform="translate(25 0) scale(-0.625 0.625) translate(0 -10)"><FishGlyph :kind="jumpA" /></g>
      </g>
      <ellipse class="lake-ripple lake-ripple--a" cx="560" cy="150" rx="22" ry="4" />
      <g class="lake-fish-jump lake-fish-jump--b" @animationiteration="jumpB = randomFishKind(jumpB)">
        <g class="lake-fish" transform="translate(25 0) scale(-0.625 0.625) translate(0 -10)"><FishGlyph :kind="jumpB" /></g>
      </g>
      <ellipse class="lake-ripple lake-ripple--b" cx="1010" cy="168" rx="18" ry="3.5" />
      <g class="lake-boat" transform="translate(-170 0)"><g class="lake-boat-bob">
        <radialGradient :id="lanternGlow">
          <stop offset="0" stop-color="#ffcf6b" stop-opacity=".55" />
          <stop offset="1" stop-color="#ffcf6b" stop-opacity="0" />
        </radialGradient>
        <ellipse class="lake-boat-light" cx="1166" cy="120" rx="80" ry="56" :fill="`url(#${lanternGlow})`" />
        <ellipse class="lake-boat-reflection" cx="1150" cy="176" rx="34" ry="5" />
        <path class="lake-boat-line" d="M1218 96 Q1236 130 1240 170" />
        <path class="lake-boat-rod" d="M1158 146 L1218 96" />
        <path class="lake-boat-pole" d="M1166 148 V112" />
        <path class="lake-boat-hull" d="M1096 146 H1206 Q1196 166 1170 168 H1124 Q1104 164 1096 146 Z" />
        <rect class="lake-boat-lantern" x="1160" y="112" width="12" height="15" rx="4" />
        <path class="lake-boat-lantern-top" d="M1161 112 H1171 M1166 106 V112" />
      </g></g>
      <g class="lake-fireflies">
        <g v-for="(fly, i) in fireflies" :key="i" class="lake-firefly" :style="fly.style">
          <circle class="lake-firefly-halo" :cx="fly.x" :cy="fly.y" r="7" />
          <circle :cx="fly.x" :cy="fly.y" r="1.9" />
        </g>
      </g>
    </svg>
  </div>
</template>

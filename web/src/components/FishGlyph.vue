<script setup lang="ts">
// 一条小鱼的 SVG 图形，放在 <svg> 里用。坐标见 models/fish.ts：40×20，鱼头朝左。
// 颜色全部交给样式表：.fish-fill（鱼身、鳍、尾）、.fish-line（细线）、.fish-band（浅色条纹）、.fish-eye。
// 条纹裁在鱼身里面，鱼身的描边挪到条纹上面画（只画一次，颜色不会变深），所以条纹不会画出身体外。
import { computed, useId } from 'vue'
import { fishShapes, type FishKind } from '../models/fish'

const props = defineProps<{ kind: FishKind }>()
const shape = computed(() => fishShapes[props.kind] ?? fishShapes.minnow)
const clipId = `fish-body-${useId()}`
</script>

<template>
  <g class="fish-glyph" :data-fish="kind">
    <path v-for="d in shape.back" :key="d" class="fish-fill fish-fin" :d="d" />
    <path class="fish-fill fish-body" :class="{ 'fish-body--banded': shape.bands.length }" :d="shape.body" />
    <template v-if="shape.bands.length">
      <clipPath :id="clipId"><path :d="shape.body" /></clipPath>
      <g :clip-path="`url(#${clipId})`">
        <path v-for="d in shape.bands" :key="d" class="fish-band" :d="d" />
      </g>
      <path class="fish-fill fish-outline" :d="shape.body" />
    </template>
    <path v-for="d in shape.lines" :key="d" class="fish-line" :d="d" />
    <circle class="fish-eye" :cx="shape.eye[0]" :cy="shape.eye[1]" :r="shape.eye[2]" />
  </g>
</template>

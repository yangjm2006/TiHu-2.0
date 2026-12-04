<script setup lang="ts">
import { computed } from 'vue'
import { skyLabels, skyLines, skyPhase } from '../sky'
import { nightFishing, setNightFishing } from '../theme'

const line = computed(() => nightFishing.value ? '灯笼亮着，字也暖了，慢慢读。' : skyLines[skyPhase.value])
</script>

<template>
  <div class="sky-badge" :data-phase="skyPhase">
    <span class="sky-badge-icon" aria-hidden="true"></span>
    <p aria-live="polite">
      <strong>{{ nightFishing ? '夜钓中' : `湖畔此刻 · ${skyLabels[skyPhase]}` }}</strong>
      <span>{{ line }}</span>
    </p>
    <span v-if="skyPhase === 'night'" class="sky-badge-actions">
      <button v-if="nightFishing" type="button" class="text-button" @click="setNightFishing(false)">收起灯笼</button>
      <button v-else type="button" class="text-button sky-badge-lantern" @click="setNightFishing(true)">点灯夜钓</button>
    </span>
  </div>
</template>

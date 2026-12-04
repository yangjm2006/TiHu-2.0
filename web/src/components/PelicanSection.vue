<script setup lang="ts">
// 按读者 id 读取鹈鹕伙伴并显示；读不到时不影响页面其他部分。
import { ref, shallowRef, watch } from 'vue'
import PelicanCompanion from './PelicanCompanion.vue'
import type { Pelican } from '../models/pelican'
import { fetchPelican } from '../services/pelican'
import { requestError } from '../services/request'

const props = defineProps<{ userId: string; editable?: boolean; owner?: string }>()
const pelican = shallowRef<Pelican>()
const error = ref('')
const retry = ref(0)

watch([() => props.userId, retry], async ([userId], _, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  pelican.value = undefined
  error.value = ''
  try {
    const result = await fetchPelican(userId, controller.signal)
    if (!controller.signal.aborted) pelican.value = result
  } catch (cause) {
    if (!controller.signal.aborted) error.value = requestError(cause)
  }
}, { immediate: true })
</script>

<template>
  <PelicanCompanion v-if="pelican" :pelican="pelican" :editable="editable" :owner="owner" @change="pelican = $event" />
  <div v-else-if="error" class="state-panel pelican-state">
    <p role="alert">鹈鹕伙伴暂时没游过来：{{ error }}</p>
    <button class="secondary-button" type="button" @click="retry++">再叫一次</button>
  </div>
  <p v-else class="state-panel pelican-state" role="status">正在叫鹈鹕过来…</p>
</template>

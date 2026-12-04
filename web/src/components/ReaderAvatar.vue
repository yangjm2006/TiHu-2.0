<script setup lang="ts">
import { ref, watch } from 'vue'

const props = defineProps<{ username: string; avatar?: string | null }>()
const failed = ref(false)
watch(() => props.avatar, () => { failed.value = false })
</script>

<template>
  <span class="reader-avatar" aria-hidden="true">
    <img v-if="avatar && !failed" :src="avatar" alt="" loading="lazy" @error="failed = true" />
    <span v-else>{{ Array.from(username)[0] }}</span>
  </span>
</template>

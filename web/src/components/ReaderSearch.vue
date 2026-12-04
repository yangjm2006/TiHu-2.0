<script setup lang="ts">
import { onUnmounted, ref } from 'vue'
import type { Reader } from '../models/social'
import { findReader } from '../services/social'
import { requestError } from '../services/request'

defineProps<{ label: string; button: string }>()
const emit = defineEmits<{ found: [reader: Reader] }>()
const username = ref('')
const error = ref('')
const pending = ref(false)
const controller = new AbortController()
onUnmounted(() => controller.abort())

async function search() {
  const name = username.value.trim()
  if (!name || pending.value) return
  pending.value = true
  error.value = ''
  try {
    const result = await findReader(name, controller.signal)
    if (!controller.signal.aborted) emit('found', result)
  } catch (cause) {
    if (!controller.signal.aborted) error.value = requestError(cause)
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <form class="reader-search" @submit.prevent="search">
    <label class="form-field">
      {{ label }}
      <input v-model="username" required :disabled="pending" />
    </label>
    <button class="secondary-button" :disabled="pending || !username.trim()">{{ button }}</button>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p>
  </form>
</template>

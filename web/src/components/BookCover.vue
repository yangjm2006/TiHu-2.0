<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { Book } from '../models/catalog'

const props = defineProps<{ book: Book; eager?: boolean }>()
const loadFailed = ref(false)
const papers = ['var(--color-tile-notebook)', 'var(--color-tile-materials)', 'var(--color-tile-oi)', 'var(--color-paper-3)']
const paper = computed(() => {
  let tone = 0
  for (const char of props.book.title) tone = (tone + char.codePointAt(0)!) % papers.length
  return papers[tone]
})
watch(() => props.book.cover, () => { loadFailed.value = false })
</script>

<template>
  <div class="book-cover">
    <img
      v-if="book.cover && !loadFailed"
      :key="book.cover"
      :src="book.cover"
      decoding="async"
      :loading="eager ? 'eager' : 'lazy'"
      alt=""
      @error="loadFailed = true"
    />
    <div v-else class="cover-placeholder" :style="{ backgroundColor: paper, color: 'var(--color-ink)' }" aria-hidden="true">
      <span>{{ book.title }}</span>
    </div>
  </div>
</template>

<style scoped>
.cover-placeholder::before {
  background: transparent;
  border: 1px solid currentColor;
  opacity: .2;
}
.cover-placeholder::after { background: currentColor; opacity: .18; }
.cover-placeholder span {
  position: relative;
  display: -webkit-box;
  -webkit-line-clamp: 4;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
</style>

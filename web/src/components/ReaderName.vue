<script setup lang="ts">
// 读者名字：真实模式下链到读者主页，演示模式没有读者主页，只显示名字。
import { demoMode } from '../demo/mode'

defineProps<{ reader: { id: string; username: string } }>()
</script>

<template>
  <span v-if="demoMode" class="reader-name">{{ reader.username }}</span>
  <RouterLink v-else class="reader-name" :to="{ name: 'reader', params: { id: reader.id } }">{{ reader.username }}</RouterLink>
</template>

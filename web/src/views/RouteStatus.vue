<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { returnDestination } from '../router/returnDestination'

const route = useRoute()
const router = useRouter()
const retrying = ref(false)

async function retry() {
  if (retrying.value) return
  retrying.value = true
  try {
    await router.replace(returnDestination(router, route.query.next) ?? { name: 'account' })
  } finally {
    retrying.value = false
  }
}
</script>

<template>
  <section class="shell account-page" aria-labelledby="route-status-heading">
    <div class="form-panel">
      <h1 id="route-status-heading">{{ route.meta.title }}</h1>
      <template v-if="route.name === 'session-unavailable'">
        <p class="description">连接恢复后，可以继续打开刚才的页面。</p>
        <button type="button" class="primary-button" :disabled="retrying" @click="retry">
          {{ retrying ? '正在重试…' : '重新连接' }}
        </button>
      </template>
      <p v-else-if="route.name === 'forbidden'" class="description">当前账号可以浏览图书、整理书单和参与讨论。</p>
      <p v-else class="description">请检查链接，或去图书广场找找想读的书。</p>
      <RouterLink :to="{ name: 'catalog' }">去图书广场</RouterLink>
    </div>
  </section>
</template>

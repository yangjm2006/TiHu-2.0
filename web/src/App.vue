<script setup lang="ts">
import { nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import SiteHeader from './components/SiteHeader.vue'
import { useSession } from './stores/session'

const main = ref<HTMLElement>()
const session = useSession()
const route = useRoute()
const router = useRouter()

onMounted(() => { void session.restore().catch(() => undefined) })
const removeNavigationListener = router.afterEach((to, from, failure) => {
  if (!failure && from.matched.length && to.path !== from.path) {
    void nextTick(() => main.value?.focus({ preventScroll: true }))
  }
})
onUnmounted(removeNavigationListener)
watch(() => session.user, (user, previous) => {
  if (!user && previous && route.meta.requiresLogin) {
    void router.replace({ name: 'login', query: { next: route.fullPath } })
  }
})
</script>

<template>
  <a class="skip-link" href="#main" @click.prevent="main?.focus()">跳到正文</a>
  <SiteHeader />
  <main id="main" ref="main" tabindex="-1">
    <p v-if="!route.matched.length || (route.meta.requiresLogin && !session.user)" class="shell list-page" role="status">正在打开页面…</p>
    <RouterView v-else />
  </main>
  <footer class="site-footer">
    <div class="footer-water" aria-hidden="true">
      <svg viewBox="0 0 2880 24" preserveAspectRatio="none">
        <path d="M0 14 Q90 4 180 14 T360 14 T540 14 T720 14 T900 14 T1080 14 T1260 14 T1440 14 T1620 14 T1800 14 T1980 14 T2160 14 T2340 14 T2520 14 T2700 14 T2880 14 V24 H0 Z" />
      </svg>
    </div>
    <span class="footer-fish" aria-hidden="true"></span>
    <span class="footer-fish footer-fish--2" aria-hidden="true"></span>
    <div class="shell footer-content">
      <span class="footer-brand"><img src="/tihu-logo.svg" alt="" width="26" height="26" />© TiHu 鹈鹕 · 湖畔的共享书房</span>
      <RouterLink :to="{ name: 'team' }">项目团队</RouterLink>
    </div>
  </footer>
</template>

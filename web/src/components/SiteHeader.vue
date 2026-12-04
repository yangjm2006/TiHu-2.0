<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { demoMode } from '../demo/mode'
import { requestError } from '../services/request'
import { useInbox } from '../stores/inbox'
import { useSession } from '../stores/session'
import { nightFishing, setNightFishing } from '../theme'

const session = useSession()
const inbox = useInbox()
const route = useRoute()
const nav = ref<HTMLElement>()
const pending = ref(false)
const errorMessage = ref('')
const avatarFailed = ref(false)
watch(() => session.user?.avatarUrl, () => { avatarFailed.value = false })

async function logout() {
  if (pending.value) return
  pending.value = true
  errorMessage.value = ''
  try {
    await session.logout()
  } catch (error) {
    if (session.user) errorMessage.value = requestError(error)
  } finally {
    pending.value = false
  }
}

function closeMenusOutside(target?: EventTarget | null) {
  for (const group of nav.value?.querySelectorAll<HTMLDetailsElement>('details[open]') ?? []) {
    if (!(target instanceof Node) || !group.contains(target)) group.open = false
  }
}

function onPointerDown(event: PointerEvent) {
  closeMenusOutside(event.target)
}

function onFocusOut(event: FocusEvent) {
  // Safari blurs the summary with no new focus target before a menu link receives its click.
  if (event.relatedTarget) closeMenusOutside(event.relatedTarget)
}

function onEscape(event: KeyboardEvent) {
  const group = (event.target as HTMLElement).closest<HTMLDetailsElement>('details[open]')
  if (!group) return
  group.open = false
  group.querySelector('summary')?.focus()
}

function onNavClick(event: MouseEvent) {
  if ((event.target as HTMLElement).closest('a')) closeMenusOutside()
}

onMounted(() => document.addEventListener('pointerdown', onPointerDown))
onUnmounted(() => document.removeEventListener('pointerdown', onPointerDown))
watch(() => route.fullPath, () => closeMenusOutside())
</script>

<template>
  <header class="site-header">
    <div class="shell header-inner">
      <RouterLink class="brand" :to="{ name: 'home' }">
        <img class="brand-logo" src="/tihu-logo.svg" alt="" width="36" height="36" />
        <span class="brand-name">TiHu<span> 鹈鹕</span></span>
      </RouterLink>
      <nav ref="nav" class="main-nav" aria-label="主导航" @keydown.esc="onEscape"
        @focusout="onFocusOut" @click="onNavClick">
        <RouterLink class="nav-direct" :class="{ 'section-active': route.name === 'book' }" :to="{ name: 'catalog' }">图书广场</RouterLink>
        <RouterLink class="nav-direct" :class="{ 'section-active': route.name === 'public-book-list' }" :to="{ name: 'public-book-lists' }">公开书单</RouterLink>
        <details class="nav-group" name="tihu-navigation">
          <summary>社区</summary>
          <div class="nav-links">
            <RouterLink v-if="!demoMode" :to="{ name: 'discussion' }" :class="{ 'section-active': route.name === 'discussion-post' }">讨论区</RouterLink>
            <RouterLink :to="{ name: 'bottles' }">漂流瓶</RouterLink>
            <RouterLink v-if="!demoMode" :to="{ name: 'feed' }">关注动态</RouterLink>
          </div>
        </details>
        <details class="nav-group" name="tihu-navigation">
          <summary>书房<template v-if="inbox.unread"><span class="unread-dot" aria-hidden="true"></span><span class="sr-only">（有未读私信）</span></template></summary>
          <div class="nav-links">
            <RouterLink :to="{ name: 'favorites' }">我的收藏</RouterLink>
            <RouterLink :to="{ name: 'book-lists', query: { scope: 'mine' } }">我的书单</RouterLink>
            <RouterLink :to="{ name: 'book-lake' }">我的书湖</RouterLink>
            <RouterLink v-if="!demoMode" :to="{ name: 'connections' }">关注与粉丝</RouterLink>
            <RouterLink v-if="!demoMode" :to="{ name: 'messages' }">站内私信<span v-if="inbox.unread"
              class="unread-badge">{{ inbox.unread > 99 ? '99+' : inbox.unread }}<span class="sr-only"> 条未读</span></span></RouterLink>
          </div>
        </details>
        <details v-if="session.user?.role === 'ADMIN'" class="nav-group" name="tihu-navigation">
          <summary>管理</summary>
          <div class="nav-links">
            <RouterLink :to="{ name: 'admin-books' }">图书管理</RouterLink>
            <RouterLink :to="{ name: 'admin-reviews' }">书评管理</RouterLink>
            <RouterLink :to="{ name: 'admin-bottles' }">漂流瓶管理</RouterLink>
            <RouterLink :to="{ name: 'admin-users' }">用户管理</RouterLink>
            <RouterLink :to="{ name: 'admin-dashboard' }">数据看板</RouterLink>
          </div>
        </details>
      </nav>
      <div class="header-account">
        <button class="secondary-button night-fishing-toggle" type="button" aria-label="夜钓模式"
          title="夜钓模式：暖色的夜读配色，湖面停在夜里" :aria-pressed="nightFishing" @click="setNightFishing(!nightFishing)">
          <svg viewBox="0 0 16 20" aria-hidden="true"><path class="lantern-handle" d="M5 4 Q8 0 11 4" /><rect x="3" y="4" width="10" height="12" rx="4" /><path class="lantern-base" d="M5 17 H11" /></svg>
          <span>夜钓</span>
        </button>
        <span v-if="demoMode" class="demo-label">演示模式</span>
        <template v-if="session.user">
          <RouterLink :key="session.user.id" class="account-name" :to="{ name: 'account' }" :aria-label="`账号设置，${session.user.username}`">
            <img v-if="session.user.avatarUrl && !avatarFailed" :src="session.user.avatarUrl" alt="" @error="avatarFailed = true" />
            <span v-else class="avatar-fallback" aria-hidden="true">{{ Array.from(session.user.username)[0] }}</span>
            <span class="account-username">{{ session.user.username }}</span>
          </RouterLink>
          <button type="button" class="text-button" :disabled="pending" @click="logout">退出</button>
        </template>
        <RouterLink v-else-if="!session.restoring" :to="{ name: 'login', query: { next: route.meta.utility ? route.query.next : route.fullPath } }">登录</RouterLink>
      </div>
    </div>
    <p v-if="errorMessage" class="shell form-error" role="alert">{{ errorMessage }}</p>
  </header>
</template>

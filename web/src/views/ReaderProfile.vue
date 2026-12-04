<script setup lang="ts">
import { computed, ref, shallowRef, watch } from 'vue'
import { useRoute } from 'vue-router'
import BadgeWall from '../components/BadgeWall.vue'
import PelicanSection from '../components/PelicanSection.vue'
import ReaderAvatar from '../components/ReaderAvatar.vue'
import type { ReaderProfile } from '../models/social'
import { requestError } from '../services/request'
import { fetchReader, setFollowing } from '../services/social'
import { useSession } from '../stores/session'

const route = useRoute()
const session = useSession()
const id = computed(() => String(route.params.id))
const profile = shallowRef<ReaderProfile>()
const loading = ref(true)
const loadError = ref('')
const actionError = ref('')
const pending = ref(false)
const revision = ref(0)
const own = computed(() => profile.value?.reader.id === session.user?.id)

watch([id, revision], async ([readerId], _, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  profile.value = undefined
  loading.value = true
  loadError.value = ''
  actionError.value = ''
  try {
    const result = await fetchReader(readerId, controller.signal)
    if (!controller.signal.aborted) profile.value = result
  } catch (cause) {
    if (!controller.signal.aborted) loadError.value = requestError(cause)
  } finally {
    if (!controller.signal.aborted) loading.value = false
  }
}, { immediate: true })

async function toggleFollow() {
  const current = profile.value
  if (!current || own.value || pending.value) return
  pending.value = true
  actionError.value = ''
  const following = !current.following
  try {
    await setFollowing(current.reader.id, following)
    if (profile.value === current) {
      profile.value = {
        ...current, following, followerCount: Math.max(0, current.followerCount + (following ? 1 : -1)),
      }
    }
  } catch (cause) {
    if (profile.value === current) actionError.value = requestError(cause)
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <section class="shell list-page">
    <RouterLink class="back-link" :to="{ name: 'connections' }">← 我的关注</RouterLink>
    <p v-if="loading" class="state-panel" role="status">正在加载读者主页…</p>
    <div v-else-if="loadError" class="state-panel">
      <p role="alert">{{ loadError }}</p>
      <button class="secondary-button" type="button" @click="revision++">重新加载</button>
    </div>
    <template v-else-if="profile">
      <header class="form-panel reader-hero">
        <ReaderAvatar class="reader-hero-avatar" :username="profile.reader.username" :avatar="profile.reader.avatar" />
        <div class="reader-hero-info">
          <h1>{{ profile.reader.username }}</h1>
          <p v-if="profile.bio" class="reader-hero-bio">{{ profile.bio }}</p>
          <p v-else-if="own" class="reader-hero-bio muted">还没写简介，去账号设置里介绍一下自己吧。</p>
          <div class="reader-stats">
            <RouterLink :to="{ name: 'reader-connections', params: { id }, query: { tab: 'followees' } }">
              <strong>{{ profile.followingCount }}</strong> 关注
            </RouterLink>
            <span aria-hidden="true">·</span>
            <RouterLink :to="{ name: 'reader-connections', params: { id }, query: { tab: 'followers' } }">
              <strong>{{ profile.followerCount }}</strong> 粉丝
            </RouterLink>
          </div>
        </div>
        <div class="reader-hero-actions">
          <RouterLink v-if="own" class="secondary-button" :to="{ name: 'account' }">
            <svg class="settings-icon" viewBox="0 0 20 20" aria-hidden="true"><circle cx="10" cy="10" r="2.6" /><path d="M10 2.5v2.2M10 15.3v2.2M2.5 10h2.2M15.3 10h2.2M4.7 4.7l1.6 1.6M13.7 13.7l1.6 1.6M4.7 15.3l1.6-1.6M13.7 6.3l1.6-1.6" /></svg>
            账号设置
          </RouterLink>
          <template v-else>
            <button class="primary-button" type="button" :disabled="pending" @click="toggleFollow">
              {{ profile.following ? '取消关注' : '关注' }}
            </button>
            <RouterLink class="secondary-button" :to="{ name: 'messages', params: { peerId: id } }">发私信</RouterLink>
          </template>
        </div>
        <p v-if="actionError" class="form-error reader-hero-error" role="alert">{{ actionError }}</p>
      </header>
      <PelicanSection :user-id="profile.reader.id" :editable="own" :owner="own ? undefined : profile.reader.username" />
      <BadgeWall :user-id="profile.reader.id" :own="own" :owner="own ? undefined : profile.reader.username" />
      <div class="settings-grid">
        <section class="form-panel" aria-labelledby="reader-reviews">
          <h2 id="reader-reviews">最近书评</h2>
          <p v-if="!profile.reviews.length" class="muted">暂无书评。</p>
          <ul v-else class="reader-content-list">
            <li v-for="review in profile.reviews" :key="review.id">
              <RouterLink :to="{ name: 'book', params: { id: review.bookId } }">{{ review.bookTitle }}</RouterLink>
              <p class="description">{{ review.content }}</p>
            </li>
          </ul>
        </section>
        <section class="form-panel" aria-labelledby="reader-lists">
          <h2 id="reader-lists">最近公开书单</h2>
          <p v-if="!profile.bookLists.length" class="muted">暂无公开书单。</p>
          <ul v-else class="reader-content-list">
            <li v-for="list in profile.bookLists" :key="list.id">
              <RouterLink :to="{ name: 'public-book-list', params: { id: list.id } }">{{ list.title }}</RouterLink>
            </li>
          </ul>
        </section>
      </div>
    </template>
  </section>
</template>

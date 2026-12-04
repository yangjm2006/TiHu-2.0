<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import DiscussionByline from '../components/DiscussionByline.vue'
import DiscussionPostForm from '../components/DiscussionPostForm.vue'
import PageControls from '../components/PageControls.vue'
import { usePage } from '../composables/usePage'
import type { DiscussionPostInput } from '../models/discussion'
import { fetchDiscussionPosts, saveDiscussionPost } from '../services/discussion'
import { requestError } from '../services/request'
import { useSession } from '../stores/session'

const session = useSession()
const router = useRouter()
const composing = ref(false)
const pending = ref(false)
const saveError = ref('')
const { page, data, loading, error, reload } = usePage(() => session.user?.id,
  (_, page, signal) => fetchDiscussionPosts(page, signal))

function setComposer(open: boolean) {
  saveError.value = ''
  composing.value = open
}

async function publish(input: DiscussionPostInput) {
  if (pending.value || !input.title || !input.content) return
  pending.value = true
  saveError.value = ''
  try {
    const { id } = await saveDiscussionPost(input)
    setComposer(false)
    if (router.currentRoute.value.name === 'discussion') await router.push({ name: 'discussion-post', params: { id } })
  } catch (cause) {
    saveError.value = requestError(cause)
  } finally {
    pending.value = false
  }
}
</script>

<template>
  <section v-keep-height="loading" class="shell list-page discussion-page">
    <div class="section-heading discussion-heading">
      <div>
        <h1>讨论区</h1>
        <p class="muted">聊聊最近读的书、想分享的发现，或想问其他读者的问题。</p>
      </div>
      <button v-if="session.user" type="button" class="primary-button" :aria-expanded="composing"
        :disabled="pending" @click="setComposer(!composing)">{{ composing ? '收起' : '发帖子' }}</button>
      <RouterLink v-else-if="!session.restoring" class="primary-button" :to="{ name: 'login', query: { next: $route.fullPath } }">
        登录发帖
      </RouterLink>
    </div>

    <DiscussionPostForm v-if="composing && session.user" :pending="pending" :error="saveError"
      @save="publish" @cancel="setComposer(false)" />

    <p v-if="loading" class="state-panel" role="status">正在加载帖子…</p>
    <div v-else-if="error" class="state-panel">
      <p role="alert">{{ error }}</p>
      <button type="button" class="secondary-button" @click="reload">重新加载</button>
    </div>
    <p v-else-if="!data?.records.length" class="state-panel">还没有帖子，来开启第一场讨论吧。</p>
    <template v-else>
      <div class="discussion-list-heading">
        <h2>最新帖子</h2>
        <span class="muted">共 {{ data.total }} 个帖子</span>
      </div>
      <ul class="discussion-list">
        <li v-for="post in data.records" :key="post.id" class="discussion-card discussion-card-preview">
          <h3><RouterLink :to="{ name: 'discussion-post', params: { id: post.id } }">{{ post.title }}</RouterLink></h3>
          <DiscussionByline :author="post.author" :create-time="post.createTime" />
          <p class="description discussion-preview">{{ post.content }}</p>
          <div class="discussion-stats muted">
            <span>{{ post.comments }} 条评论</span>
            <span :class="{ 'discussion-liked': post.liked }">{{ post.likes }} 个赞</span>
          </div>
        </li>
      </ul>
      <PageControls v-model="page" :pages="data.pages" />
    </template>
  </section>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import PageControls from '../components/PageControls.vue'
import { usePage } from '../composables/usePage'
import type { Page, Review } from '../models/reading'
import { changeBan, fetchUsers, grantAdmin, type ManagedUser } from '../services/admin'
import { fetchReviews, removeReview } from '../services/reading'
import { requestError } from '../services/request'
import { useSession } from '../stores/session'

const route = useRoute()
const session = useSession()
const users = computed(() => route.name === 'admin-users')
const { page, data, loading, error, reload } = usePage<ManagedUser | Review, boolean>(
  users, (showUsers, page, signal): Promise<Page<ManagedUser | Review>> =>
    showUsers ? fetchUsers(page, signal) : fetchReviews(null, page, signal),
)

const failure = ref('')
const pending = ref(false)
const notice = ref('')
watch(users, () => {
  failure.value = ''
  notice.value = ''
})

async function perform(action: () => Promise<unknown>, message: string) {
  if (pending.value) return
  const showingUsers = users.value
  pending.value = true
  failure.value = ''
  notice.value = ''
  try {
    await action()
    if (users.value === showingUsers) {
      notice.value = message
      reload()
    }
  } catch (cause) {
    if (users.value === showingUsers) failure.value = requestError(cause)
  } finally {
    pending.value = false
  }
}

function ban(user: ManagedUser) {
  if (user.id === session.user?.id || user.role === 'ADMIN') return
  const next = !user.banned
  if (next && !confirm(`封禁 ${user.username} 24 小时？`)) return
  void perform(() => changeBan(user.id, next), next ? '用户已封禁。' : '用户已解封。')
}

function promote(user: ManagedUser) {
  if (confirm(`授予 ${user.username} 管理员权限？`)) {
    void perform(() => grantAdmin(user.username), '管理员权限已授予。')
  }
}

function remove(review: Review) {
  const kind = review.parentId ? '回复' : '书评'
  if (confirm(review.parentId ? '删除这条回复？' : '删除这条书评及其回复？')) {
    void perform(() => removeReview(review.id, true), `${kind}已删除。`)
  }
}
</script>

<template>
  <section v-keep-height="loading" class="shell list-page">
    <h1>{{ users ? '用户管理' : '书评管理' }}</h1>
    <p v-if="notice" class="feedback" role="status">{{ notice }}</p>
    <p v-if="failure" class="form-error feedback" role="alert">{{ failure }}</p>
    <p v-if="loading" class="state-panel" role="status">正在加载…</p>
    <div v-else-if="error" class="state-panel">
      <p role="alert">{{ error }}</p><button class="secondary-button" @click="reload">重试</button>
    </div>
    <p v-else-if="!data?.records.length" class="state-panel">暂无记录。</p>
    <template v-else>
      <ul class="list-books">
        <li v-for="item in data.records" :key="item.id">
          <template v-if="'role' in item">
            <div>
              <strong>{{ item.username }}</strong>
              <p class="muted">{{ item.role === 'ADMIN' ? '管理员' : item.banned ? '已封禁' : '读者' }}</p>
            </div>
            <div v-if="item.role !== 'ADMIN' && item.id !== session.user?.id" class="inline-actions">
              <button v-if="!item.banned" class="text-button" :disabled="pending" @click="promote(item)">授予管理权限</button>
              <button class="secondary-button" :disabled="pending" @click="ban(item)">{{ item.banned ? '解封' : '封禁 24 小时' }}</button>
            </div>
          </template>
          <template v-else>
            <div>
              <p class="muted">
                {{ item.username || '读者' }} · {{ item.parentId ? '回复' : '书评' }} ·
                <RouterLink v-if="item.bookTitle" :to="{ name: 'book', params: { id: item.bookId } }">《{{ item.bookTitle }}》</RouterLink>
                <span v-else>图书已下架</span>
              </p>
              <p class="description">{{ item.content }}</p>
            </div>
            <button class="danger-button" :disabled="pending" @click="remove(item)">删除</button>
          </template>
        </li>
      </ul>
      <PageControls v-model="page" :pages="data.pages" />
    </template>
  </section>
</template>

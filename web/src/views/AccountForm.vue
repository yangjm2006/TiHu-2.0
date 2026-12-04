<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { demoMode } from '../demo/mode'
import { hasValidUsernameLength } from '../models/session'
import { returnDestination } from '../router/returnDestination'
import { fetchMailStatus, register } from '../services/account'
import { requestError } from '../services/request'
import { useSession } from '../stores/session'

const route = useRoute()
const router = useRouter()
const session = useSession()
const isRegistration = computed(() => route.name === 'register')
const username = ref('')
const password = ref('')
const pending = ref(false)
const errorMessage = ref('')
const notice = ref('')
const emailEnabled = ref(false)
const mailController = new AbortController()

onMounted(async () => {
  if (demoMode) return
  try {
    emailEnabled.value = (await fetchMailStatus(mailController.signal)).enabled
  } catch {
    // Password login remains available when the email status check fails.
  }
})
onUnmounted(() => mailController.abort())

watch(isRegistration, () => {
  password.value = ''
  errorMessage.value = ''
})

async function submit() {
  if (pending.value) return
  const submittedFrom = route.fullPath
  const next = route.query.next
  const credentials = { username: username.value.trim(), password: password.value }
  const registering = isRegistration.value && !demoMode
  notice.value = ''
  errorMessage.value = ''
  if (!demoMode && (!credentials.username || !credentials.password)) {
    errorMessage.value = '请输入用户名和密码。'
    return
  }
  if (registering && (
    !hasValidUsernameLength(credentials.username) ||
    !/^(?=.*[a-z])(?=.*\d)[a-z\d]{6,12}$/i.test(credentials.password)
  )) {
    errorMessage.value = '用户名需为 2–10 个字符，密码需为 6–12 位英文字母和数字的组合。'
    return
  }

  pending.value = true
  try {
    if (registering) {
      await register(credentials)
      if (route.fullPath !== submittedFrom) return
      await router.replace({ name: 'login', query: { next } })
      notice.value = '注册成功，请登录。'
    } else {
      await session.login(credentials)
      if (route.fullPath !== submittedFrom) return
      const returnTo = returnDestination(router, next)
      if (returnTo && router.options.history.state.back === returnTo) router.back()
      else await router.replace(returnTo ?? { name: 'catalog' })
    }
  } catch (error) {
    if (route.fullPath === submittedFrom) errorMessage.value = requestError(error)
  } finally {
    password.value = ''
    pending.value = false
  }
}
</script>

<template>
  <section class="shell account-page">
    <form class="form-panel" @submit.prevent="submit">
      <p class="eyebrow">{{ demoMode || !isRegistration ? '欢迎回到湖边' : '成为湖边的读者' }}</p>
      <h1>{{ demoMode || !isRegistration ? '登录 TiHu' : '注册 TiHu' }}</h1>
      <p v-if="demoMode" class="muted">用演示账号走进湖畔书房，体验评分、书评和书单。</p>
      <template v-else>
        <label class="form-field">
          <span>用户名</span>
          <input v-model="username" autocomplete="username" required :disabled="pending" />
        </label>
        <label class="form-field">
          <span>密码</span>
          <input
            v-model="password"
            type="password"
            :autocomplete="isRegistration ? 'new-password' : 'current-password'"
            required
            :disabled="pending"
          />
        </label>
        <p v-if="isRegistration" class="muted">用户名可含中文，长度为 2–10 个字符。密码 6–12 位，需同时包含英文字母和数字。</p>
      </template>
      <p v-if="notice" role="status">{{ notice }}</p>
      <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
      <button type="submit" class="primary-button" :disabled="pending">
        {{ pending ? '正在提交…' : demoMode ? '进入演示' : isRegistration ? '注册' : '登录' }}
      </button>
      <RouterLink v-if="!demoMode" :replace="typeof route.query.next === 'string'"
        :to="{ name: isRegistration ? 'login' : 'register', query: { next: route.query.next } }">
        {{ isRegistration ? '已有账号，去登录' : '注册新账号' }}
      </RouterLink>
      <RouterLink v-if="!isRegistration && emailEnabled" :to="{ name: 'password-reset', query: { next: route.query.next } }">忘记密码</RouterLink>
    </form>
  </section>
</template>

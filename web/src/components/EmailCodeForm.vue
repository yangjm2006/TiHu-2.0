<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { demoMode } from '../demo/mode'
import { bindEmail, fetchEmailStatus, fetchMailStatus, requestEmailBinding, requestPasswordReset, resetPassword } from '../services/account'
import { requestError } from '../services/request'

const props = defineProps<{ mode: 'bind' | 'reset' }>()
const binding = props.mode === 'bind'
const controller = new AbortController()
const enabled = ref(false)
const loading = ref(true)
const pending = ref(false)
const boundAddress = ref<string | null>(null)
const address = ref('')
const password = ref('')
const code = ref('')
const done = ref(false)
const notice = ref('')
const error = ref('')
const addressField = ref<HTMLInputElement>()
const passwordField = ref<HTMLInputElement>()

onMounted(async () => {
  try {
    if (demoMode) return
    if (binding) {
      const result = await fetchEmailStatus(controller.signal)
      enabled.value = result.enabled
      boundAddress.value = result.address
    } else {
      enabled.value = (await fetchMailStatus(controller.signal)).enabled
    }
  } catch (cause) {
    if (!controller.signal.aborted) error.value = requestError(cause)
  } finally {
    loading.value = false
  }
})
onUnmounted(() => controller.abort())

async function perform(action: () => Promise<void>) {
  if (pending.value) return
  pending.value = true
  notice.value = ''
  error.value = ''
  try {
    await action()
  } catch (cause) {
    error.value = requestError(cause)
  } finally {
    pending.value = false
  }
}

function sendCode() {
  if (!addressField.value?.reportValidity() || (binding && !passwordField.value?.reportValidity())) return
  const email = address.value.trim()
  void perform(async () => {
    if (binding) await requestEmailBinding(email, password.value)
    else await requestPasswordReset(email)
    notice.value = binding ? '已请求验证码，请查收邮件。' : '如果邮箱已绑定，验证码会发送到该邮箱。'
  })
}

function confirmCode() {
  const email = address.value.trim()
  void perform(async () => {
    if (binding) {
      boundAddress.value = (await bindEmail(email, password.value, code.value)).address
      address.value = ''
      notice.value = '邮箱已验证并绑定。'
    } else {
      await resetPassword(email, code.value, password.value)
      done.value = true
      notice.value = '密码已重置，请使用新密码登录。'
    }
    password.value = ''
    code.value = ''
  })
}
</script>

<template>
  <!-- 账号设置里的「绑定邮箱」：和其他设置卡片一样，标签在左、控件在右 -->
  <form v-if="binding" class="settings-card" aria-labelledby="settings-email-title" @submit.prevent="confirmCode">
    <header class="settings-card-head">
      <h2 id="settings-email-title">绑定邮箱</h2>
      <p>验证邮箱后，忘记密码时可以通过邮件找回。</p>
    </header>
    <div class="settings-row">
      <div class="settings-label"><span>当前邮箱</span></div>
      <div class="settings-control settings-value">
        <span v-if="loading" class="muted" role="status">正在读取邮箱设置…</span>
        <span v-else-if="!enabled && !error" class="muted">邮箱服务暂未启用。</span>
        <template v-else-if="boundAddress"><strong>{{ boundAddress }}</strong><span class="settings-tag">已验证</span></template>
        <span v-else class="muted">还没有绑定邮箱</span>
      </div>
    </div>
    <template v-if="enabled">
      <div class="settings-row">
        <div class="settings-label"><label for="settings-email">{{ boundAddress ? '新邮箱地址' : '邮箱地址' }}</label></div>
        <div class="settings-control">
          <input id="settings-email" ref="addressField" v-model="address" class="settings-input" type="email" autocomplete="email" maxlength="100" required :disabled="pending" />
        </div>
      </div>
      <div class="settings-row">
        <div class="settings-label"><label for="settings-email-password">当前密码</label><p>确认是你本人在操作。</p></div>
        <div class="settings-control">
          <input id="settings-email-password" ref="passwordField" v-model="password" class="settings-input" type="password" autocomplete="current-password" maxlength="72" required :disabled="pending" />
        </div>
      </div>
      <div class="settings-row">
        <div class="settings-label"><label for="settings-email-code">验证码</label><p>6 位数字，发到上面的邮箱。</p></div>
        <div class="settings-control settings-inline">
          <input id="settings-email-code" v-model="code" class="settings-input settings-code" inputmode="numeric" autocomplete="one-time-code" pattern="[0-9]{6}" maxlength="6" required :disabled="pending" />
          <button class="secondary-button" type="button" :disabled="pending" @click="sendCode">发送验证码</button>
        </div>
      </div>
    </template>
    <footer v-if="enabled || error" class="settings-card-foot">
      <p v-if="error" class="form-error" role="alert">{{ error }}</p>
      <p v-else-if="notice" class="settings-notice" role="status">{{ notice }}</p>
      <button v-if="enabled" class="primary-button" type="submit" :disabled="pending">验证并绑定</button>
    </footer>
  </form>
  <form v-else class="form-panel" @submit.prevent="confirmCode">
    <h1>找回密码</h1>
    <p v-if="loading" class="muted" role="status">正在读取邮箱设置…</p>
    <p v-else-if="!enabled && !error" class="muted">邮箱服务暂未启用。</p>
    <template v-if="enabled && !done">
      <label class="form-field">
        邮箱地址
        <input ref="addressField" v-model="address" type="email" autocomplete="email" maxlength="100" required :disabled="pending" />
      </label>
      <button class="secondary-button" type="button" :disabled="pending" @click="sendCode">发送验证码</button>
      <label class="form-field">
        邮箱验证码
        <input v-model="code" inputmode="numeric" autocomplete="one-time-code" pattern="[0-9]{6}" maxlength="6" required :disabled="pending" />
      </label>
      <label class="form-field">
        新密码
        <input v-model="password" type="password" autocomplete="new-password" pattern="(?=.*[a-zA-Z])(?=.*[0-9])[a-zA-Z0-9]{6,12}" minlength="6" maxlength="12" required :disabled="pending" />
        <span class="muted">6–12 位，包含字母和数字。</span>
      </label>
      <button class="primary-button" type="submit" :disabled="pending">重置密码</button>
    </template>
    <p v-if="notice" role="status">{{ notice }}</p>
    <p v-if="error" class="form-error" role="alert">{{ error }}</p>
    <RouterLink :to="{ name: 'login', query: { next: $route.query.next } }">返回登录</RouterLink>
  </form>
</template>

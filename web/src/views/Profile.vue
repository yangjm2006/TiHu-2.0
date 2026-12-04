<script setup lang="ts">
// 账号设置：参考 GitHub / Notion / 豆瓣的设置页，左侧分组导航，右侧一组一张卡片；
// 每张卡片里「标签 + 说明」在左、控件在右对齐，保存按钮和结果提示放在卡片底栏。
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import EmailCodeForm from '../components/EmailCodeForm.vue'
import BadgeWall from '../components/BadgeWall.vue'
import PelicanSection from '../components/PelicanSection.vue'
import { demoMode } from '../demo/mode'
import { hasValidUsernameLength } from '../models/session'
import { changePassword, compressAvatar } from '../services/account'
import { requestError } from '../services/request'
import { useSession } from '../stores/session'

const session = useSession()
const username = ref(session.user?.username || '')
const avatar = ref(session.user?.avatarUrl ?? '')
const clearAvatar = ref(false)
const avatarUrlInput = computed({
  get: () => avatar.value.startsWith('data:image/') ? '' : avatar.value,
  set: (url: string) => { avatar.value = url },
})
const bio = ref(session.user?.bio ?? '')
const bioLimit = 500
const avatarFailed = ref(false)
const avatarPreview = computed(() => clearAvatar.value ? '' : avatar.value.trim())
watch(avatarPreview, () => { avatarFailed.value = false })
const hasAvatar = computed(() => !!avatarPreview.value)
const fileInput = ref<HTMLInputElement>()

type Scope = 'profile' | 'password'
const pending = ref(false)
const scope = ref<Scope>('profile')
const error = ref('')
const notice = ref('')

function reset(next: Scope) {
  scope.value = next
  error.value = ''
  notice.value = ''
}

async function pickAvatar(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file || pending.value) return
  pending.value = true
  reset('profile')
  try {
    avatar.value = await compressAvatar(file)
    clearAvatar.value = false
    avatarFailed.value = false
    notice.value = '头像已裁剪好，点「保存资料」后生效。'
  } catch (cause) {
    error.value = requestError(cause)
  } finally {
    pending.value = false
  }
}

function removeAvatar() {
  reset('profile')
  clearAvatar.value = true
  notice.value = '头像会在保存后移除。'
}

function undoRemove() {
  reset('profile')
  clearAvatar.value = false
}

const oldPassword = ref('')
const newPassword = ref('')

async function submit(target: Scope, action: () => Promise<void>, success: string) {
  if (pending.value) return
  pending.value = true
  reset(target)
  try {
    await action()
    notice.value = success
  } catch (cause) {
    error.value = requestError(cause)
  } finally {
    pending.value = false
  }
}

function save() {
  const name = username.value.trim()
  const image = avatarPreview.value
  const intro = bio.value.trim()
  void submit('profile', async () => {
    if (name !== session.user?.username && !hasValidUsernameLength(name)) {
      throw new Error('用户名需为 2–10 个字符。')
    }
    if (intro.length > bioLimit) throw new Error(`个人简介最多 ${bioLimit} 个字。`)
    await session.saveProfile({ username: name, avatarUrl: image, bio: intro })
    username.value = name
    avatar.value = image
    clearAvatar.value = false
    bio.value = intro
  }, '个人资料已保存。')
}

function savePassword() {
  const id = session.user?.id
  if (!id) return
  void submit('password', async () => {
    if (!/^(?=.*[a-z])(?=.*\d)[a-z\d]{6,12}$/i.test(newPassword.value)) {
      throw new Error('新密码需为 6–12 位，并包含字母和数字。')
    }
    try { await changePassword(id, oldPassword.value, newPassword.value) }
    finally { oldPassword.value = ''; newPassword.value = '' }
  }, '密码已修改。')
}

// 左侧导航：点一下滚到对应分组，滚动时高亮当前分组
const sections = [
  { group: '账号', items: [{ id: 'settings-profile', label: '个人资料' }, { id: 'settings-security', label: '账号安全' }] },
  { group: '湖畔', items: [{ id: 'settings-pelican', label: '鹈鹕伙伴' }, { id: 'settings-badges', label: '成就徽章' }] },
]
const current = ref('settings-profile')
let observer: IntersectionObserver | undefined

function jump(id: string) {
  current.value = id
  document.getElementById(id)?.scrollIntoView({ behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth', block: 'start' })
}

onMounted(() => {
  observer = new IntersectionObserver(entries => {
    const visible = entries.filter(entry => entry.isIntersecting).sort((a, b) => a.boundingClientRect.top - b.boundingClientRect.top)
    if (visible[0]) current.value = visible[0].target.id
  }, { rootMargin: '-90px 0px -60% 0px' })
  sections.flatMap(section => section.items).forEach(item => {
    const element = document.getElementById(item.id)
    if (element) observer?.observe(element)
  })
})
onBeforeUnmount(() => observer?.disconnect())
</script>

<template>
  <section class="shell list-page settings-page">
    <div class="section-heading settings-heading">
      <div>
        <p class="eyebrow">湖边的小屋</p>
        <h1>账号设置</h1>
        <p class="muted">管理你在湖边的名字、头像、密码和邮箱。</p>
      </div>
    </div>

    <div class="settings-layout">
      <aside class="settings-aside">
        <div v-if="session.user" class="settings-identity">
          <span class="settings-identity-avatar" aria-hidden="true">
            <img v-if="session.user.avatarUrl" :src="session.user.avatarUrl" alt="" />
            <span v-else>{{ Array.from(session.user.username)[0] }}</span>
          </span>
          <span class="settings-identity-text">
            <strong>{{ session.user.username }}</strong>
            <RouterLink v-if="!demoMode" :to="{ name: 'reader', params: { id: session.user.id } }">查看读者主页 →</RouterLink>
            <span v-else class="muted">个人账号</span>
          </span>
        </div>
        <nav class="settings-nav" aria-label="设置分组">
          <template v-for="section in sections" :key="section.group">
            <p class="settings-nav-group">{{ section.group }}</p>
            <button v-for="item in section.items" :key="item.id" type="button" :aria-current="current === item.id ? 'true' : undefined"
              @click="jump(item.id)">{{ item.label }}</button>
          </template>
        </nav>
      </aside>

      <div class="settings-main">
        <!-- 个人资料 -->
        <form id="settings-profile" class="settings-card" aria-labelledby="settings-profile-title" @submit.prevent="save">
          <header class="settings-card-head">
            <h2 id="settings-profile-title">个人资料</h2>
            <p>会显示在你的读者主页、书评和漂流瓶旁边。</p>
          </header>

          <div class="settings-row">
            <div class="settings-label"><span>头像</span><p>支持常见图片格式，会自动裁成正方形并压缩。</p></div>
            <div class="settings-control">
              <div class="avatar-editor">
                <div class="avatar-preview" aria-hidden="true">
                  <img v-if="avatarPreview && !avatarFailed" :src="avatarPreview" alt="" @error="avatarFailed = true" />
                  <span v-else>{{ Array.from(username || '读')[0] }}</span>
                </div>
                <div class="avatar-actions">
                  <input ref="fileInput" class="sr-only" type="file" accept="image/*" tabindex="-1" @change="pickAvatar" />
                  <button type="button" class="secondary-button" :disabled="pending" @click="fileInput?.click()">上传新头像</button>
                  <button v-if="clearAvatar" type="button" class="text-button" :disabled="pending" @click="undoRemove">撤销移除</button>
                  <button v-else-if="hasAvatar" type="button" class="text-button settings-remove" :disabled="pending" @click="removeAvatar">移除</button>
                </div>
              </div>
              <details class="settings-more">
                <summary>改用图片网址</summary>
                <input id="settings-avatar-url" v-model="avatarUrlInput" class="settings-input" type="url" placeholder="https://" aria-label="头像图片网址"
                  :disabled="pending || clearAvatar" />
              </details>
            </div>
          </div>

          <div class="settings-row">
            <div class="settings-label"><label for="settings-username">用户名</label><p id="settings-username-hint">可含中文，长度为 2–10 个字符。</p></div>
            <div class="settings-control">
              <input id="settings-username" v-model="username" class="settings-input" autocomplete="username" required
                aria-describedby="settings-username-hint" :disabled="pending" />
            </div>
          </div>

          <div class="settings-row">
            <div class="settings-label"><label for="settings-bio">个人简介</label><p id="settings-bio-hint">喜欢读什么、最近在读什么。</p></div>
            <div class="settings-control">
              <textarea id="settings-bio" v-model="bio" class="settings-input" rows="4" :maxlength="bioLimit" aria-describedby="settings-bio-hint"
                placeholder="写给湖边的其他读者看。" :disabled="pending" />
              <span class="field-hint" aria-live="polite">{{ bio.length }} / {{ bioLimit }}</span>
            </div>
          </div>

          <footer class="settings-card-foot">
            <p v-if="scope === 'profile' && error" class="form-error" role="alert">{{ error }}</p>
            <p v-else-if="scope === 'profile' && notice" class="settings-notice" role="status">{{ notice }}</p>
            <button class="primary-button" :disabled="pending">保存资料</button>
          </footer>
        </form>

        <!-- 账号安全 -->
        <div id="settings-security" class="settings-group">
          <form v-if="!demoMode" class="settings-card" aria-labelledby="settings-password-title" @submit.prevent="savePassword">
            <header class="settings-card-head">
              <h2 id="settings-password-title">修改密码</h2>
              <p>登录 TiHu 时用的密码。忘了的话，可以用绑定的邮箱找回。</p>
            </header>
            <div class="settings-row">
              <div class="settings-label"><label for="settings-old-password">当前密码</label></div>
              <div class="settings-control">
                <input id="settings-old-password" v-model="oldPassword" class="settings-input" type="password" autocomplete="current-password" required :disabled="pending" />
              </div>
            </div>
            <div class="settings-row">
              <div class="settings-label"><label for="settings-new-password">新密码</label><p id="settings-new-password-hint">6–12 位，包含字母和数字。</p></div>
              <div class="settings-control">
                <input id="settings-new-password" v-model="newPassword" class="settings-input" type="password" autocomplete="new-password" required
                  minlength="6" maxlength="12" aria-describedby="settings-new-password-hint" :disabled="pending" />
              </div>
            </div>
            <footer class="settings-card-foot">
              <p v-if="scope === 'password' && error" class="form-error" role="alert">{{ error }}</p>
              <p v-else-if="scope === 'password' && notice" class="settings-notice" role="status">{{ notice }}</p>
              <button class="primary-button" :disabled="pending">更新密码</button>
            </footer>
          </form>
          <EmailCodeForm v-if="!demoMode" mode="bind" />
          <section v-if="demoMode" class="settings-card" aria-labelledby="settings-security-title">
            <header class="settings-card-head">
              <h2 id="settings-security-title">账号安全</h2>
              <p>演示模式没有连接后端，修改密码和绑定邮箱要登录真实账号后使用。</p>
            </header>
          </section>
        </div>

        <!-- 鹈鹕伙伴与徽章 -->
        <div v-if="session.user" id="settings-pelican" class="settings-group">
          <PelicanSection :user-id="session.user.id" editable />
        </div>
        <div v-if="session.user" id="settings-badges" class="settings-group">
          <BadgeWall :user-id="session.user.id" own />
        </div>
      </div>
    </div>
  </section>
</template>

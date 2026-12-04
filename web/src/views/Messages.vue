<script setup lang="ts">
import { computed, nextTick, ref, shallowRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ReaderAvatar from '../components/ReaderAvatar.vue'
import ReaderSearch from '../components/ReaderSearch.vue'
import { usePage } from '../composables/usePage'
import type { Conversation, Reader } from '../models/social'
import { requestError } from '../services/request'
import { fetchConversations, fetchMessages, fetchReader, markConversationRead, sendMessage } from '../services/social'
import { useInbox } from '../stores/inbox'
import { useSession } from '../stores/session'

const route = useRoute()
const router = useRouter()
const session = useSession()
const inbox = useInbox()
const peerId = computed(() => typeof route.params.peerId === 'string' && route.params.peerId ? route.params.peerId : undefined)
const { page, data, loading, error, reloadInBackground } = usePage(peerId, fetchMessages)
const messages = computed(() => data.value?.records.slice().reverse() ?? [])
const conversations = shallowRef<Conversation[]>([])
const peer = shallowRef<Reader>()
const inboxLoading = ref(true)
const inboxError = ref('')
const peerError = ref('')
const composeError = ref('')
const draft = ref('')
const sending = ref(false)
const peerRevision = ref(0)
const timeline = ref<HTMLOListElement>()
let hasLoadedConversations = false
let readThrough: { peerId: string; messageId: string } | undefined
let scrollToLatest = false

watch(() => inbox.revision, async (_, previous, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  if (previous !== undefined) {
    if (peerId.value && peerError.value && peerId.value !== session.user?.id) peerRevision.value++
    if (peerId.value && page.value === 1) reloadInBackground()
  }
  try {
    const result = await fetchConversations(controller.signal)
    if (!controller.signal.aborted) {
      conversations.value = result
      inboxError.value = ''
      hasLoadedConversations = true
    }
  } catch (cause) {
    if (!controller.signal.aborted && !hasLoadedConversations) inboxError.value = requestError(cause)
  } finally {
    if (!controller.signal.aborted) inboxLoading.value = false
  }
}, { immediate: true })

watch(peerId, () => {
  draft.value = ''
  composeError.value = ''
  readThrough = undefined
  scrollToLatest = false
})
watch([peerId, peerRevision], async ([id], _, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  peer.value = undefined
  peerError.value = ''
  if (!id) return
  if (id === session.user?.id) {
    peerError.value = '不能给自己发送私信。'
    return
  }
  try {
    const result = await fetchReader(id, controller.signal)
    if (!controller.signal.aborted) peer.value = result.reader
  } catch (cause) {
    if (!controller.signal.aborted) peerError.value = requestError(cause)
  }
}, { immediate: true })

async function markRead() {
  const id = peerId.value
  if (!id || page.value !== 1 || document.visibilityState !== 'visible') return
  // 只标记本次加载的消息，避免把请求期间刚到的新消息一起标为已读。
  const newestIncoming = data.value?.records.find(message => message.senderId === id)
  if (!newestIncoming || (readThrough?.peerId === id && readThrough.messageId === newestIncoming.id)) return
  const pending = { peerId: id, messageId: newestIncoming.id }
  readThrough = pending
  try {
    const { updated } = await markConversationRead(id, pending.messageId)
    if (updated) void inbox.sync()
  } catch {
    if (readThrough === pending) readThrough = undefined
  }
}

watch(data, async () => {
  if (page.value !== 1) return
  const list = timeline.value
  const atBottom = !list || list.scrollHeight - list.scrollTop - list.clientHeight <= 24
  const shouldScroll = scrollToLatest || atBottom
  scrollToLatest = false
  void markRead()
  await nextTick()
  if (shouldScroll && timeline.value) timeline.value.scrollTop = timeline.value.scrollHeight
})

function openConversation(reader: Reader) {
  if (reader.id === session.user?.id) {
    composeError.value = '不能给自己发送私信。'
    return
  }
  composeError.value = ''
  void router.push({ name: 'messages', params: { peerId: reader.id } })
}

async function submit() {
  const id = peer.value?.id
  const text = draft.value.trim()
  if (!id || !text || text.length > 2000 || sending.value) return
  sending.value = true
  composeError.value = ''
  try {
    await sendMessage(id, text)
    if (peerId.value === id) {
      draft.value = ''
      scrollToLatest = true
      page.value = 1
    }
    void inbox.sync()
  } catch (cause) {
    if (peerId.value === id) composeError.value = requestError(cause)
  } finally {
    sending.value = false
  }
}

function displayTime(value: string) {
  return value.slice(0, 16).replace('T', ' ')
}
</script>

<template>
  <section class="shell list-page">
    <div class="section-heading">
      <h1>站内私信</h1>
    </div>
    <div class="chat-layout">
      <aside class="form-panel chat-inbox" aria-labelledby="inbox-heading">
        <h2 id="inbox-heading">会话</h2>
        <ReaderSearch label="收件人用户名" button="打开会话" @found="openConversation" />
        <p v-if="inboxError" class="form-error" role="alert">{{ inboxError }}</p>
        <p v-else-if="inboxLoading && !conversations.length" class="muted" role="status">正在加载会话…</p>
        <p v-else-if="!conversations.length" class="muted">暂无会话。</p>
        <ul v-if="conversations.length" class="chat-peers" role="list">
          <li v-for="conversation in conversations" :key="conversation.peerId">
            <RouterLink v-if="conversation.peerUser" class="chat-peer"
              :aria-current="conversation.peerId === peerId ? 'page' : undefined"
              :to="{ name: 'messages', params: { peerId: conversation.peerId } }">
              <ReaderAvatar :username="conversation.peerUser.username" :avatar="conversation.peerUser.avatar" />
              <span class="chat-peer-copy">
                <strong>{{ conversation.peerUser.username }}
                  <span v-if="conversation.unreadCount && (conversation.peerId !== peerId || page > 1)" class="unread-badge">{{
                    conversation.unreadCount > 99 ? '99+' : conversation.unreadCount }}<span class="sr-only"> 条未读</span></span>
                </strong>
                <span class="muted chat-preview">{{ conversation.lastMessage }}</span>
                <time v-if="conversation.lastTime" class="muted chat-peer-time" :datetime="conversation.lastTime">
                  {{ displayTime(conversation.lastTime) }}
                </time>
              </span>
            </RouterLink>
            <span v-else class="muted">该账号已不可用</span>
          </li>
        </ul>
      </aside>

      <section class="form-panel chat-thread" aria-labelledby="thread-heading">
        <h2 id="thread-heading">
          <RouterLink v-if="peer" :to="{ name: 'reader', params: { id: peer.id } }">{{ peer.username }}</RouterLink>
          <template v-else>聊天记录</template>
        </h2>
        <p v-if="peerError" class="form-error" role="alert">{{ peerError }}</p>
        <p v-else-if="!peerId" class="muted">选择已有会话，或按用户名发起私信。</p>
        <template v-else>
          <div v-if="data && data.pages > 1" class="inline-actions chat-pagination" aria-label="聊天记录分页">
            <button class="secondary-button" type="button" :disabled="loading || sending || page >= data.pages" @click="page++">更早的消息</button>
            <span>第 {{ page }} / {{ data.pages }} 页</span>
            <button class="secondary-button" type="button" :disabled="loading || sending || page <= 1" @click="page--">更新的消息</button>
          </div>
          <p v-if="loading" class="muted" role="status">正在加载聊天记录…</p>
          <p v-else-if="error" class="form-error" role="alert">{{ error }}</p>
          <p v-else-if="!messages.length" class="muted">暂无聊天记录。</p>
          <ol v-else ref="timeline" class="chat-messages" aria-label="当前聊天记录" role="list">
            <li v-for="message in messages" :key="message.id" class="chat-message"
              :class="{ 'chat-message-own': message.senderId === session.user?.id }">
              <span class="chat-message-meta">
                {{ message.senderId === session.user?.id ? '我' : peer?.username }}
                <time v-if="message.createdAt" :datetime="message.createdAt">{{ displayTime(message.createdAt) }}</time>
              </span>
              <p class="chat-bubble">{{ message.content }}</p>
            </li>
          </ol>
          <form v-if="peer" class="chat-compose" @submit.prevent="submit">
            <label class="form-field">私信内容
              <textarea v-model="draft" rows="3" maxlength="2000" required :disabled="sending" />
            </label>
            <button class="primary-button" :disabled="sending || !draft.trim()">{{ sending ? '发送中…' : '发送私信' }}</button>
          </form>
        </template>
        <p v-if="composeError" class="form-error" role="alert">{{ composeError }}</p>
      </section>
    </div>
  </section>
</template>

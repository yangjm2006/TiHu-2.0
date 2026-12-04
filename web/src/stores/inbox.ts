import { defineStore } from 'pinia'
import { ref, watch } from 'vue'
import { demoMode } from '../demo/mode'
import { fetchUnreadCount, subscribeToMessageUpdates } from '../services/social'
import { useSession } from './session'

const fallbackInterval = 5_000
const streamTimeout = 35_000

export const useInbox = defineStore('inbox', () => {
  const session = useSession()
  const unread = ref(0)
  const revision = ref(0)
  let controller: AbortController | undefined

  async function sync() {
    if (demoMode || !session.user) return
    revision.value++
    controller?.abort()
    const active = new AbortController()
    controller = active
    try {
      const count = await fetchUnreadCount(active.signal)
      if (!active.signal.aborted) unread.value = count
    } catch {
      // 角标只是提示，失败时保留上一次的数字，下一轮再试。
    }
  }

  watch(() => session.user?.id, (id, _, onCleanup) => {
    unread.value = 0
    if (!id || demoMode) return

    let connected = false
    let stopped = false
    let stream: AbortController | undefined
    let retry: ReturnType<typeof setTimeout> | undefined

    async function connect() {
      const active = new AbortController()
      stream = active
      const timeout = setTimeout(() => active.abort(), streamTimeout)
      try {
        await subscribeToMessageUpdates(active.signal, event => {
          if (active.signal.aborted || (event !== 'ready' && event !== 'changed')) return
          connected = true
          void sync()
        })
      } catch {
        // 推送暂不可用时，定时同步仍会继续。
      } finally {
        clearTimeout(timeout)
        active.abort()
        const delay = connected ? 1_000 : fallbackInterval
        connected = false
        if (!stopped) retry = setTimeout(connect, delay)
      }
    }

    function onVisible() {
      if (document.visibilityState === 'visible') void sync()
    }

    const poller = setInterval(() => { if (!connected) onVisible() }, fallbackInterval)
    onCleanup(() => {
      stopped = true
      stream?.abort()
      controller?.abort()
      clearTimeout(retry)
      clearInterval(poller)
      document.removeEventListener('visibilitychange', onVisible)
    })
    document.addEventListener('visibilitychange', onVisible)
    void sync()
    void connect()
  }, { immediate: true })

  return { unread, revision, sync }
})

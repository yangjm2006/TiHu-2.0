import { ref, shallowRef, watch, type WatchSource } from 'vue'
import type { Page } from '../models/reading'
import { requestError } from '../services/request'

export function usePage<T, Query>(
  query: WatchSource<Query>,
  load: (query: Query, page: number, signal: AbortSignal) => Promise<Page<T>>,
) {
  const page = ref(1)
  const data = shallowRef<Page<T>>()
  const loading = ref(true)
  const error = ref('')
  const revision = shallowRef({ background: false })

  watch(query, () => { page.value = 1 }, { flush: 'sync' })
  watch([query, page, revision], async ([filter, activePage, refresh], [previousFilter, previousPage, previousRefresh], onCleanup) => {
    const controller = new AbortController()
    onCleanup(() => controller.abort())
    const background = refresh !== previousRefresh && refresh.background && Object.is(filter, previousFilter)
      && activePage === previousPage && !!data.value && !loading.value && !error.value
    loading.value = !background
    error.value = ''
    try {
      const result = await load(filter, activePage, controller.signal)
      if (controller.signal.aborted) return
      const last = Math.max(result.pages, 1)
      if (activePage > last) page.value = last
      else data.value = result
    } catch (cause) {
      if (!controller.signal.aborted && !background) error.value = requestError(cause)
    } finally {
      if (!controller.signal.aborted) loading.value = false
    }
  }, { immediate: true })

  return {
    page, data, loading, error,
    reload: () => { revision.value = { background: false } },
    reloadInBackground: () => { revision.value = { background: true } },
  }
}

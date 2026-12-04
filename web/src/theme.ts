import { readonly, ref } from 'vue'

const nightFishingKey = 'tihu.nightFishing'
const system = window.matchMedia('(prefers-color-scheme: dark)')

function read(key: string) {
  try { return localStorage.getItem(key) } catch { return null }
}

function write(key: string, value: string) {
  try { localStorage.setItem(key, value) } catch { /* Keep this tab's selection. */ }
}

const fishing = ref(read(nightFishingKey) === 'on')
/** 夜钓模式：暖色的夜间阅读配色，湖面固定在夜里。 */
export const nightFishing = readonly(fishing)

function applyTheme() {
  const theme = fishing.value || system.matches ? 'dark' : 'light'
  const root = document.documentElement
  root.dataset.theme = theme
  if (fishing.value) root.dataset.reading = 'night-fishing'
  else delete root.dataset.reading
  document.querySelector('meta[name="theme-color"]')
    ?.setAttribute('content', fishing.value ? '#0b0f17' : theme === 'dark' ? '#04111a' : '#f6fcfd')
}

export function setNightFishing(on: boolean) {
  fishing.value = on
  write(nightFishingKey, on ? 'on' : 'off')
  applyTheme()
}

system.addEventListener('change', applyTheme)
window.addEventListener('storage', event => {
  if (event.key !== nightFishingKey) return
  fishing.value = event.newValue === 'on'
  applyTheme()
})
applyTheme()

<script setup lang="ts">
import { computed, ref, useId, watch } from 'vue'
import { RouterLink, useRouter, type RouteLocationRaw } from 'vue-router'

const props = withDefaults(defineProps<{
  pages: number
  label?: string
  pageLink?: (page: number) => RouteLocationRaw
}>(), { label: '分页' })
const page = defineModel<number>({ required: true })
const router = useRouter()
const inputId = useId()
const jump = ref('')
const jumpError = ref('')

const current = computed(() => Math.min(page.value, Math.max(props.pages, 1)))
const numbers = computed(() => {
  const last = props.pages
  const active = current.value
  if (last <= 7) return Array.from({ length: last }, (_, index) => index + 1)
  if (active <= 4) return [1, 2, 3, 4, 5, 'end', last]
  if (active >= last - 3) return [1, 'start', last - 4, last - 3, last - 2, last - 1, last]
  return [1, 'start', active - 1, active, active + 1, 'end', last]
})

function goTo(target: number) {
  if (target < 1 || target > props.pages || target === current.value) return
  if (props.pageLink) void router.push(props.pageLink(target))
  else page.value = target
}

function controlFor(target: number, active = false) {
  const disabled = target < 1 || target > props.pages
  if (props.pageLink && !disabled) {
    return { element: RouterLink, attrs: { to: props.pageLink(target), ariaCurrentValue: active ? 'page' : 'false' } }
  }
  return {
    element: 'button',
    attrs: { type: 'button', disabled, 'aria-current': active ? 'page' : undefined, onClick: () => goTo(target) },
  }
}

const previous = computed(() => controlFor(current.value - 1))
const next = computed(() => controlFor(current.value + 1))
const items = computed(() => numbers.value.map(value => typeof value === 'number'
  ? { key: value, control: controlFor(value, current.value === value) }
  : { key: value }))

function clearJump() {
  jump.value = ''
  jumpError.value = ''
}

watch([page, () => props.pages], clearJump)

function submitJump() {
  const input = jump.value.trim().normalize('NFKC')
  const target = Number(input)
  if (!/^\d+$/.test(input) || !Number.isSafeInteger(target) || target < 1 || target > props.pages) {
    jumpError.value = `请输入 1 到 ${props.pages} 之间的整数页码。`
    return
  }
  clearJump()
  goTo(target)
}
</script>

<template>
  <nav v-if="pages > 1" class="pagination" :aria-label="label">
    <div class="pagination-controls">
      <component :is="previous.element" v-bind="previous.attrs" class="pagination-button pagination-prev" aria-label="上一页">
        <span class="pagination-arrow" aria-hidden="true">‹</span>
        <span class="pagination-direction">上一页</span>
      </component>
      <ul class="pagination-numbers">
        <li v-for="item in items" :key="item.key">
          <component v-if="item.control" :is="item.control.element" v-bind="item.control.attrs"
            class="pagination-button" :aria-label="`第 ${item.key} 页`">{{ item.key }}</component>
          <span v-else class="pagination-gap" aria-hidden="true">…</span>
        </li>
      </ul>
      <component :is="next.element" v-bind="next.attrs" class="pagination-button pagination-next" aria-label="下一页">
        <span class="pagination-direction">下一页</span>
        <span class="pagination-arrow" aria-hidden="true">›</span>
      </component>
    </div>
    <div class="pagination-details">
      <span role="status">第 {{ current }} / {{ pages }} 页</span>
      <form v-if="pages > 7" class="pagination-jump" @submit.prevent="submitJump">
        <label :for="inputId">跳至</label>
        <input :id="inputId" v-model="jump" type="text" inputmode="numeric" autocomplete="off" aria-label="跳至页码"
          :aria-invalid="jumpError ? 'true' : undefined" :aria-describedby="jumpError ? `${inputId}-error` : undefined"
          @input="jumpError = ''" />
        <button type="submit" class="pagination-button">跳转</button>
      </form>
      <p v-if="jumpError" :id="`${inputId}-error`" class="form-error pagination-error" role="alert">{{ jumpError }}</p>
    </div>
  </nav>
</template>

<style scoped>
.pagination {
  container: pager / inline-size;
  display: grid;
  gap: 10px;
  justify-items: center;
  margin-top: var(--pagination-margin, 32px);
  color: var(--color-muted);
  font-size: .9rem;
}
.pagination-controls {
  display: grid;
  grid-template-areas: "previous numbers next";
  align-items: center;
  justify-content: center;
  gap: 6px;
  max-width: 100%;
}
.pagination-prev { grid-area: previous; }
.pagination-next { grid-area: next; }
.pagination-numbers {
  grid-area: numbers;
  display: flex;
  align-items: center;
  gap: 4px;
  margin: 0;
  padding: 5px;
  list-style: none;
  overflow-x: auto;
}
.pagination-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-width: 44px;
  min-height: 44px;
  padding: 0 9px;
  color: var(--color-ink);
  background: var(--color-surface);
  border: 1px solid var(--color-rule);
  border-radius: var(--radius-s);
  font-weight: 650;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.pagination-button:not(:disabled):hover { background: var(--color-paper-2); }
.pagination-button[aria-current="page"],
.pagination-button[aria-current="page"]:hover {
  color: var(--color-accent-ink);
  background: var(--color-accent);
  border-color: var(--color-accent);
}
.pagination-arrow { font-size: 1.3em; line-height: 1; }
.pagination-gap { display: inline-block; min-width: 15px; text-align: center; }
.pagination-details, .pagination-jump {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-wrap: wrap;
  gap: 8px;
}
.pagination-details { column-gap: 14px; }
.pagination-jump input {
  box-sizing: border-box;
  width: 4.5em;
  min-width: 0;
  min-height: 40px;
  padding: 0 6px;
  text-align: center;
  color: var(--color-ink);
  background: var(--color-surface);
  border: 1px solid var(--color-rule);
  border-radius: var(--radius-s);
}
.pagination-jump button { min-height: 40px; }
.pagination-error { flex-basis: 100%; text-align: center; }

@container pager (max-width: 510px) {
  .pagination-direction { display: none; }
}
@container pager (max-width: 460px) {
  .pagination-controls { gap: 3px; }
  .pagination-numbers { gap: 3px; }
  .pagination-button { min-width: 40px; padding-inline: 6px; }
}
@container pager (max-width: 400px) {
  .pagination-controls {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    grid-template-areas: "numbers numbers" "previous next";
  }
  .pagination-prev { justify-self: end; }
  .pagination-next { justify-self: start; }
  .pagination-direction { display: inline; }
  .pagination-prev, .pagination-next { padding-inline: 12px; }
}
@container pager (max-width: 325px) {
  .pagination-numbers { gap: 2px; }
  .pagination-numbers .pagination-button { min-width: 36px; padding-inline: 4px; }
}
</style>

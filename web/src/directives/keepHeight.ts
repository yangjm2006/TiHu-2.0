import type { ObjectDirective } from 'vue'

// Keep the page from shrinking while a loading panel temporarily replaces a list.
export const keepHeight: ObjectDirective<HTMLElement, boolean> = {
  beforeUpdate(element, { value, oldValue }) {
    if (value && !oldValue) element.style.minHeight = `${element.getBoundingClientRect().height}px`
  },
  updated(element, { value, oldValue }) {
    if (!value && oldValue) element.style.removeProperty('min-height')
  },
}

import type { Router } from 'vue-router'

/** Return only to a known content page inside this application. */
export function returnDestination(router: Router, next: unknown): string | undefined {
  if (typeof next !== 'string' || !next.startsWith('/') || next.startsWith('//') || next.includes('\\')) return
  const target = router.resolve(next)
  if (target.name && !target.meta.utility) return target.fullPath
}

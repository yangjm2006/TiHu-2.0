import { demoMode } from '../demo/mode'
import type { BadgeKey, BadgeState, BadgeWall } from '../models/badge'
import { badges } from '../models/badge'
import { request, requestData } from './request'

const demoKey = 'tihu.demo.badges'

/** 演示模式：按演示数据算一遍，算法和后端 BadgeController 相同。 */
async function demoWall(): Promise<BadgeWall> {
  const [{ demoCatalog }, { readDemo }, { demoAccount }, { demoBookListStats }, { demoBottleCounts }] = await Promise.all([
    import('../demo/catalog'), import('../demo/reading'), import('../demo/account'),
    import('../demo/book-lists'), import('../demo/bottles'),
  ])
  const data = readDemo()
  const reads = data.favorites
    .filter(bookId => data.statuses[bookId] === 'READ' && data.readAt[bookId])
    .map(bookId => ({ bookId, at: data.readAt[bookId] }))
    .sort((a, b) => a.at.localeCompare(b.at))
  const tagsOf = (bookId: string) => new Set(demoCatalog.find(book => book.id === bookId)?.tags ?? [])
  const hour = (at: string) => Number(at.slice(11, 13))
  const month = (at: string) => Number(at.slice(5, 7))

  const months = new Map<string, number>()
  for (const read of reads) months.set(read.at.slice(0, 7), (months.get(read.at.slice(0, 7)) ?? 0) + 1)

  let window: Set<string>[] = []
  let crossBest = 0
  for (const read of reads) {
    const tags = tagsOf(read.bookId)
    if (!tags.size) { window = []; continue }
    while (window.some(previous => [...previous].some(tag => tags.has(tag)))) window.shift()
    window.push(tags)
    crossBest = Math.max(crossBest, window.length)
  }

  const weekStarts = [...new Set(reads.map(read => {
    const day = new Date(`${read.at.slice(0, 10)}T00:00:00`)
    day.setDate(day.getDate() - (day.getDay() + 6) % 7)
    return day.getTime()
  }))].sort((a, b) => a - b)
  let weekBest = 0
  let run = 0
  weekStarts.forEach((week, index) => {
    run = index && Math.round((week - weekStarts[index - 1]) / 86_400_000) === 7 ? run + 1 : 1
    weekBest = Math.max(weekBest, run)
  })

  const bottles = demoBottleCounts()
  const progress: Record<BadgeKey, number> = {
    ten_fish: Math.max(0, ...months.values()),
    cross_current: crossBest,
    four_seasons: new Set(reads.map(read => Math.floor(month(read.at) % 12 / 3))).size,
    every_week: weekBest,
    dawn_mist: reads.filter(read => hour(read.at) >= 5 && hour(read.at) < 7).length,
    midnight: reads.filter(read => hour(read.at) < 4).length,
    echo: data.reviews.filter(review => review.userId === demoAccount.id).reduce((sum, review) => sum + review.likeCount, 0),
    scales: Object.keys(data.scores).length,
    school: 0,
    full_creel: demoBookListStats().largest,
    first_bottle: bottles.thrown,
    postman: bottles.replies,
  }

  let saved: Record<string, { earnedAt: string; seen: boolean }> = {}
  try { saved = JSON.parse(sessionStorage.getItem(demoKey) ?? '{}') } catch { /* 从头算 */ }
  const now = new Date()
  const stamp = new Date(now.getTime() - now.getTimezoneOffset() * 60_000).toISOString().slice(0, 19)
  for (const badge of badges) {
    if (progress[badge.key] >= badge.need && !saved[badge.key]) saved[badge.key] = { earnedAt: stamp, seen: false }
  }
  sessionStorage.setItem(demoKey, JSON.stringify(saved))

  return {
    userId: demoAccount.id,
    badges: badges.map(badge => ({
      key: badge.key,
      progress: Math.min(progress[badge.key], badge.need),
      need: badge.need,
      earned: !!saved[badge.key],
      earnedAt: saved[badge.key]?.earnedAt ?? null,
      fresh: !!saved[badge.key] && !saved[badge.key].seen,
    })),
  }
}

function normalize(wall: BadgeWall): BadgeWall {
  // 只留前端认识的徽章，按前端的顺序排
  const known = new Map(wall.badges.map(item => [item.key, item]))
  return {
    userId: String(wall.userId),
    badges: badges.flatMap(info => {
      const state: BadgeState | undefined = known.get(info.key)
      return state ? [state] : []
    }),
  }
}

/** 某位读者的徽章墙。 */
export async function fetchBadges(userId: string, signal?: AbortSignal): Promise<BadgeWall> {
  if (demoMode) return demoWall()
  return normalize(await requestData<BadgeWall>(`/badges/${userId}`, { signal }, true))
}

/** 自己看过徽章墙了，去掉「新」标记。 */
export async function markBadgesSeen() {
  if (demoMode) {
    try {
      const saved: Record<string, { earnedAt: string; seen: boolean }> = JSON.parse(sessionStorage.getItem(demoKey) ?? '{}')
      for (const item of Object.values(saved)) item.seen = true
      sessionStorage.setItem(demoKey, JSON.stringify(saved))
    } catch { /* 下次再标 */ }
    return
  }
  await request('/badges/me/seen', { method: 'POST' }, true)
}

const announcedKey = 'tihu.badges.announced'

/**
 * 刚做完一件事（读完一本、扔出瓶子、回信）后，看看有没有新得到的徽章。
 * 每枚徽章只提示一次；读不到时返回空列表。
 */
export async function newBadgeNames(userId: string): Promise<string[]> {
  try {
    const wall = await fetchBadges(userId)
    let announced: string[] = []
    try { announced = JSON.parse(sessionStorage.getItem(announcedKey) ?? '[]') } catch { /* 当作没提示过 */ }
    const fresh = wall.badges.filter(item => item.fresh && !announced.includes(`${userId}:${item.key}`))
    if (!fresh.length) return []
    try {
      sessionStorage.setItem(announcedKey, JSON.stringify([...announced, ...fresh.map(item => `${userId}:${item.key}`)]))
    } catch { /* 存不下就下次再提示 */ }
    return fresh.flatMap(item => badges.find(info => info.key === item.key)?.name ?? [])
  } catch {
    return []
  }
}

export function badgeNewsText(names: string[]) {
  return names.length ? `得到了徽章${names.map(name => `「${name}」`).join('')}！` : ''
}

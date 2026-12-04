/** 漂流瓶书评：把一句书摘装进瓶子扔进湖里，随机漂到另一位读者手里，对方可以回一句话。 */

export type BottleStatus = 'DRIFTING' | 'HELD' | 'REPLIED' | 'HIDDEN' | 'REMOVED' | 'WITHDRAWN'

export interface BottleReader {
  id: string
  username: string
}

export interface Bottle {
  id: string
  book: { id: string; title: string; author?: string | null; removed?: boolean }
  quote: string
  note: string | null
  status: BottleStatus
  /** 是不是我扔的 */
  mine: boolean
  sender: BottleReader | null
  /** 捞到的人；投放者只在收到回信后才看得到 */
  finder: BottleReader | null
  reply: string | null
  /** 投放者举报过这条回信，回信不再显示 */
  replyReported: boolean
  replyAt: string | null
  foundAt: string | null
  createTime: string
  /** 投放者还没看过的新回信 */
  fresh: boolean
}

export interface BottleLimits {
  throwPerDay: number
  pickPerDay: number
  quoteMax: number
  noteMax: number
  replyMax: number
  holdDays: number
}

export interface BottleOverview {
  limits: BottleLimits
  today: { thrown: number; picked: number }
  /** 湖上还有多少个能漂到我手里的瓶子 */
  inLake: number
  holding: Bottle | null
  thrown: Bottle[]
  found: Bottle[]
  freshReplies: number
}

// 与后端 BottleController 保持一致
export const bottleLimits: BottleLimits = {
  throwPerDay: 3, pickPerDay: 5, quoteMax: 120, noteMax: 50, replyMax: 50, holdDays: 3,
}

/** 投放者眼里瓶子的去向。 */
export const bottleFate: Record<BottleStatus, string> = {
  DRIFTING: '还在湖上漂',
  HELD: '被一位读者捞起来了，等回信',
  REPLIED: '收到回信',
  HIDDEN: '被举报，暂时收起来等管理员看看',
  REMOVED: '被管理员收走了',
  WITHDRAWN: '已收回',
}

/** 和后端相同的长度检查：按字（码点）数。 */
export function textLength(value: string) {
  return Array.from(value.trim()).length
}

export function hasLink(value: string) {
  return /(https?:\/\/|www\.)/i.test(value)
}

/** 发出前的检查，返回错误文字或空字符串。 */
export function bottleTextError(value: string, max: number, label: string, required = true) {
  const length = textLength(value)
  if (required && !length) return `${label}还空着。`
  if (length > max) return `${label}最多 ${max} 个字。`
  if (hasLink(value)) return `${label}里不能放链接。`
  return ''
}

export function shortDate(value: string | null | undefined) {
  if (!value) return ''
  return value.replace('T', ' ').slice(5, 16)
}

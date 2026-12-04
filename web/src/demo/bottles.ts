// 演示模式的漂流瓶：几位虚构读者先往湖里扔了些瓶子，状态存在 sessionStorage。
import type { Bottle, BottleOverview } from '../models/bottle'
import { bottleLimits } from '../models/bottle'
import { demoAccount, readDemoProfile } from './account'
import { demoCatalog } from './catalog'
import { localNow } from './reading'
import { ApiError } from '../services/request'

interface DemoBottle {
  id: string
  bookId: string
  quote: string
  note: string | null
  sender: { id: string; username: string }
  status: Bottle['status']
  finder: { id: string; username: string } | null
  reply: string | null
  replyAt: string | null
  foundAt: string | null
  createTime: string
  fresh: boolean
  replyReported?: boolean
}

interface DemoState {
  bottles: DemoBottle[]
  /** 放回或举报过的瓶子，不会再漂回来 */
  passed: string[]
  /** 每天扔过、捞过的次数，键是日期 */
  days: Record<string, { thrown: number; picked: number }>
  nextId: number
}

const key = 'tihu.demo.bottles'
const shore = [
  { id: '901', username: '芦苇边的阿青' },
  { id: '902', username: '夜航船' },
  { id: '903', username: '捞月亮的人' },
  { id: '904', username: '湖心亭' },
]

function bookId(title: string) {
  return demoCatalog.find(book => book.title === title)?.id ?? demoCatalog[0].id
}

function seed(): DemoState {
  const drift = (id: string, title: string, quote: string, note: string | null, sender: number, day: string): DemoBottle => ({
    id, bookId: bookId(title), quote, note, sender: shore[sender], status: 'DRIFTING',
    finder: null, reply: null, replyAt: null, foundAt: null, createTime: `${day}T21:14:00`, fresh: false,
  })
  return {
    bottles: [
      drift('1', '小王子', '真正重要的东西，用眼睛是看不见的。', '今晚把它读完了，想找个人说说。', 0, '2026-11-20'),
      drift('2', '三体', '给岁月以文明，而不是给文明以岁月。', null, 1, '2026-11-21'),
      drift('3', '围城', '城外的人想冲进去，城里的人想逃出来。', '结婚前一周读的，心情复杂。', 2, '2026-11-22'),
      drift('4', '平凡的世界', '生活不能等待别人来安排，要自己去争取和奋斗。', null, 3, '2026-11-23'),
      drift('5', '局外人', '我觉得我过去曾经是幸福的，现在仍然是幸福的。', '看完愣了很久。', 1, '2026-11-24'),
      {
        id: '6', bookId: bookId('白夜行'), quote: '我的天空里没有太阳，总是黑夜，但并不暗。',
        note: '扔个瓶子试试看。', sender: { id: demoAccount.id, username: demoAccount.username }, status: 'REPLIED',
        finder: shore[2], reply: '读到这句的那晚我也没睡着。谢谢你的瓶子。', replyAt: '2026-11-24T23:40:00',
        foundAt: '2026-11-24T22:05:00', createTime: '2026-11-23T20:30:00', fresh: true,
      },
    ],
    passed: [],
    days: {},
    nextId: 7,
  }
}

function read(): DemoState {
  try {
    const saved = sessionStorage.getItem(key)
    if (saved) return JSON.parse(saved)
  } catch { /* 读不到就从头来 */ }
  return seed()
}

function change<T>(action: (state: DemoState) => T): T {
  const state = read()
  const deadline = new Date()
  deadline.setDate(deadline.getDate() - bottleLimits.holdDays)
  for (const item of state.bottles) {
    if (item.status === 'HELD' && item.foundAt && new Date(item.foundAt) <= deadline) {
      state.passed.push(item.id)
      item.status = 'DRIFTING'
      item.finder = null
      item.foundAt = null
    }
  }
  const result = action(state)
  sessionStorage.setItem(key, JSON.stringify(state))
  return result
}

function today(state: DemoState) {
  const day = localNow().slice(0, 10)
  return (state.days[day] ??= { thrown: 0, picked: 0 })
}

function view(item: DemoBottle): Bottle {
  const book = demoCatalog.find(entry => entry.id === item.bookId)
  const mine = item.sender.id === demoAccount.id
  const showReply = item.status === 'REPLIED' && !item.replyReported
  return {
    id: item.id,
    book: { id: item.bookId, title: book?.title ?? '未知的书', author: book?.author ?? null },
    quote: item.quote,
    note: item.note,
    status: item.status,
    mine,
    sender: mine ? { id: demoAccount.id, username: readDemoProfile().username } : item.sender,
    finder: !mine || showReply ? item.finder : null,
    reply: showReply ? item.reply : null,
    replyReported: !!item.replyReported,
    replyAt: showReply ? item.replyAt : null,
    foundAt: item.foundAt,
    createTime: item.createTime,
    fresh: mine && item.fresh,
  }
}

function fail(message: string): never {
  throw new Error(message)
}

function held(state: DemoState, id: string) {
  const item = state.bottles.find(item => item.id === id && item.status === 'HELD' && item.finder?.id === demoAccount.id)
  if (!item) throw new ApiError(404, '这个瓶子已经不在你手里了。')
  return item
}

export function demoOverview(): BottleOverview {
  return change(state => {
    const thrown = state.bottles.filter(item => item.sender.id === demoAccount.id && item.status !== 'WITHDRAWN')
      .sort((a, b) => b.createTime.localeCompare(a.createTime))
    const fresh = thrown.filter(item => item.fresh).length
    const result: BottleOverview = {
      limits: bottleLimits,
      today: { ...today(state) },
      inLake: state.bottles.filter(item => item.status === 'DRIFTING' && item.sender.id !== demoAccount.id
        && !state.passed.includes(item.id)).length,
      holding: (() => {
        const item = state.bottles.find(entry => entry.status === 'HELD' && entry.finder?.id === demoAccount.id)
        return item ? view(item) : null
      })(),
      thrown: thrown.map(view),
      found: state.bottles.filter(item => item.status === 'REPLIED' && item.finder?.id === demoAccount.id)
        .sort((a, b) => (b.replyAt ?? '').localeCompare(a.replyAt ?? '')).map(view),
      freshReplies: fresh,
    }
    for (const item of thrown) item.fresh = false
    return result
  })
}

export function demoThrow(bookIdValue: string, quote: string, note: string | null): Bottle {
  return change(state => {
    const counts = today(state)
    if (counts.thrown >= bottleLimits.throwPerDay) fail(`今天已经扔了 ${bottleLimits.throwPerDay} 个瓶子，明天再来吧。`)
    counts.thrown++
    const item: DemoBottle = {
      id: String(state.nextId++), bookId: bookIdValue, quote, note,
      sender: { id: demoAccount.id, username: demoAccount.username }, status: 'DRIFTING',
      finder: null, reply: null, replyAt: null, foundAt: null, createTime: localNow(), fresh: false,
    }
    state.bottles.push(item)
    return view(item)
  })
}

export function demoPick(): Bottle {
  return change(state => {
    if (state.bottles.some(item => item.status === 'HELD' && item.finder?.id === demoAccount.id)) {
      fail('手里还有一个瓶子没回呢，回一句或者放回湖里再捞。')
    }
    const counts = today(state)
    if (counts.picked >= bottleLimits.pickPerDay) fail(`今天已经捞了 ${bottleLimits.pickPerDay} 个瓶子，明天再来吧。`)
    const candidates = state.bottles.filter(item => item.status === 'DRIFTING' && item.sender.id !== demoAccount.id
      && !state.passed.includes(item.id))
    if (!candidates.length) fail('湖面上暂时没有漂来的瓶子。')
    const item = candidates[Math.floor(Math.random() * candidates.length)]
    counts.picked++
    item.status = 'HELD'
    item.finder = { id: demoAccount.id, username: readDemoProfile().username }
    item.foundAt = localNow()
    return view(item)
  })
}

export function demoReply(id: string, reply: string): Bottle {
  return change(state => {
    const item = held(state, id)
    item.status = 'REPLIED'
    item.reply = reply
    item.replyAt = localNow()
    return view(item)
  })
}

export function demoRelease(id: string) {
  change(state => {
    const item = held(state, id)
    item.status = 'DRIFTING'
    item.finder = null
    item.foundAt = null
    state.passed.push(id)
  })
}

export function demoReport(id: string) {
  change(state => {
    const item = state.bottles.find(entry => entry.id === id) ?? fail('瓶子不存在。')
    if (item.sender.id === demoAccount.id) {
      if (item.status !== 'REPLIED' || item.replyReported) fail('这条回信无法再次举报。')
      item.replyReported = true
      item.fresh = false
      return
    }
    held(state, id)
    item.status = 'DRIFTING'
    item.finder = null
    item.foundAt = null
    state.passed.push(id)
  })
}

export function demoWithdraw(id: string) {
  change(state => {
    const item = state.bottles.find(entry => entry.id === id && entry.sender.id === demoAccount.id)
      ?? fail('瓶子不存在。')
    if (item.status !== 'DRIFTING' && item.status !== 'HIDDEN') fail('瓶子已经被人捞起来了，收不回了。')
    item.status = 'WITHDRAWN'
  })
}

/** 给徽章用：扔出去的瓶子数、回过的瓶子数。 */
export function demoBottleCounts() {
  const { bottles } = read()
  return {
    thrown: bottles.filter(item => item.sender.id === demoAccount.id && !['WITHDRAWN', 'REMOVED'].includes(item.status)).length,
    replies: bottles.filter(item => item.finder?.id === demoAccount.id && item.status === 'REPLIED').length,
  }
}

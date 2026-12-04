import { demoMode } from '../demo/mode'
import type { Book } from '../models/catalog'
import { isFishKind, randomFishKind, type FishKind } from '../models/fish'
import type { LakeCatch, LakeFish, Rarity } from '../models/lake'
import { ApiError, requestData } from './request'

function rarityOf(book: Pick<Book, 'averageScore' | 'ratingCount'>): Rarity {
  if (!book.ratingCount || book.averageScore == null) return 'COMMON'
  if (book.averageScore >= 9) return 'GOLD'
  return book.averageScore >= 8 ? 'SILVER' : 'COMMON'
}

/** 演示模式按与后端相同的规则，在浏览器里加权随机捞一本。 */
async function demoCatch(exclude: string[], signedIn: boolean): Promise<LakeCatch> {
  const [{ demoCatalog }, { readDemo }] = await Promise.all([import('../demo/catalog'), import('../demo/reading')])
  const data = signedIn ? readDemo() : { scores: {}, favorites: [], statuses: {} } as Pick<ReturnType<typeof readDemo>, 'scores' | 'favorites' | 'statuses'>
  const taste = new Map<string, number>()
  const add = (bookId: string, weight: number) => {
    for (const tag of demoCatalog.find(book => book.id === bookId)?.tags ?? []) taste.set(tag, (taste.get(tag) ?? 0) + weight)
  }
  for (const [bookId, score] of Object.entries(data.scores)) add(bookId, score - 5)
  for (const bookId of data.favorites) add(bookId, data.statuses[bookId] === 'WANT' || !data.statuses[bookId] ? 1 : 2)

  const known = new Set([...data.favorites, ...Object.keys(data.scores)])
  let pool = demoCatalog.filter(book => !exclude.includes(book.id) && !known.has(book.id))
  if (!pool.length) pool = demoCatalog.filter(book => !exclude.includes(book.id))
  if (!pool.length) throw new ApiError(404, '湖里暂时没有新的鱼了')

  const weightOf = (book: Book) => {
    const quality = book.ratingCount && book.averageScore != null ? book.averageScore / 2 : 2.5
    const affinity = (book.tags ?? []).reduce((sum, tag) => sum + (taste.get(tag) ?? 0), 0)
    return Math.max(1, 1 + quality + 3 * affinity)
  }
  let roll = Math.random() * pool.reduce((sum, book) => sum + weightOf(book), 0)
  const book = pool.find(candidate => (roll -= weightOf(candidate)) < 0) ?? pool[pool.length - 1]
  await new Promise(resolve => setTimeout(resolve, 300))
  return {
    book,
    rarity: rarityOf(book),
    matchedTags: (book.tags ?? []).filter(tag => (taste.get(tag) ?? 0) > 0)
      .sort((a, b) => taste.get(b)! - taste.get(a)!).slice(0, 3),
    personalized: [...taste.values()].some(weight => weight !== 0),
    onShelf: data.favorites.includes(book.id),
  }
}

/** 鹈鹕捕鱼：按读者口味随机推荐一本书；exclude 是这一轮已经捞过的书。 */
export async function catchBook(exclude: string[], signedIn: boolean, signal?: AbortSignal): Promise<LakeCatch> {
  if (demoMode) return demoCatch(exclude, signedIn)
  const params = new URLSearchParams()
  if (exclude.length) params.set('exclude', exclude.slice(-50).join(','))
  const result = await requestData<LakeCatch>('/lake/catch', { signal, params }, true)
  return { ...result, book: { ...result.book, id: String(result.book.id) } }
}

const demoKindsKey = 'tihu.demo.fishKinds'

/** 演示模式：鱼第一次游进书湖时随机挑一种造型，存在浏览器里，以后不变。 */
function demoFishKinds(bookIds: string[]) {
  let kinds: Record<string, FishKind> = {}
  try { kinds = JSON.parse(localStorage.getItem(demoKindsKey) ?? '{}') ?? {} } catch { /* 读不到就当没有 */ }
  let changed = false
  for (const bookId of bookIds) {
    if (isFishKind(kinds[bookId])) continue
    kinds[bookId] = randomFishKind()
    changed = true
  }
  if (changed) {
    try { localStorage.setItem(demoKindsKey, JSON.stringify(kinds)) } catch { /* 存不下时退回按书固定的鱼种 */ }
  }
  return kinds
}

/** 我的书湖：所有读过的书，按读完时间从早到晚。 */
export async function fetchMyFish(signal: AbortSignal): Promise<LakeFish[]> {
  if (demoMode) {
    const [{ demoCatalog, demoRatingAverage }, { readDemo }] = await Promise.all([import('../demo/catalog'), import('../demo/reading')])
    const data = readDemo()
    const read = data.favorites.filter(bookId => data.statuses[bookId] === 'READ')
    const kinds = demoFishKinds(read)
    return read
      .flatMap(bookId => {
        const book = demoCatalog.find(item => item.id === bookId)
        if (!book) return []
        const score = data.scores[bookId] ?? null
        return [{
          bookId, title: book.title, author: book.author,
          readAt: data.readAt[bookId] ?? new Date().toISOString().slice(0, 19),
          score, averageScore: demoRatingAverage(book, score), tags: book.tags ?? [], kind: kinds[bookId],
        }]
      })
      .sort((a, b) => a.readAt.localeCompare(b.readAt))
  }
  const fish = await requestData<LakeFish[]>('/lake/fish', { signal }, true)
  return fish.map(item => ({
    ...item, bookId: String(item.bookId), tags: item.tags ?? [], kind: isFishKind(item.kind) ? item.kind : null,
  }))
}

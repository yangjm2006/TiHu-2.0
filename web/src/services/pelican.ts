import { demoMode } from '../demo/mode'
import type { AccessoryKey, Pelican, PelicanStats } from '../models/pelican'
import { validWearing } from '../models/pelican'
import { requestData } from './request'

const demoKey = 'tihu.demo.pelican'

function demoSaved(): { name: string | null; wearing: string[] } {
  try {
    const saved = sessionStorage.getItem(demoKey)
    if (saved) return JSON.parse(saved)
  } catch { /* 读不到就用默认值 */ }
  return { name: null, wearing: [] }
}

async function demoPelican(): Promise<Pelican> {
  const [{ demoCatalog }, { readDemo }, { demoAccount }, { demoBookListStats }] = await Promise.all([
    import('../demo/catalog'), import('../demo/reading'), import('../demo/account'), import('../demo/book-lists'),
  ])
  const data = readDemo()
  const read = data.favorites.filter(bookId => data.statuses[bookId] === 'READ')
  const tags = new Set(read.flatMap(bookId => demoCatalog.find(book => book.id === bookId)?.tags ?? []))
  const stats: PelicanStats = {
    booksRead: read.length,
    reviews: data.reviews.filter(review => review.userId === demoAccount.id && !review.parentId).length,
    publicLists: demoBookListStats().publicCount,
    tagKinds: tags.size,
    nightReads: read.filter(bookId => {
      const hour = Number(data.readAt[bookId]?.slice(11, 13))
      return hour >= 22 || hour < 5
    }).length,
  }
  const saved = demoSaved()
  return { userId: demoAccount.id, name: saved.name, wearing: validWearing(saved.wearing, stats), stats }
}

function normalize(pelican: Pelican): Pelican {
  return { ...pelican, userId: String(pelican.userId), wearing: validWearing(pelican.wearing ?? [], pelican.stats) }
}

/** 某位读者的鹈鹕。 */
export async function fetchPelican(userId: string, signal?: AbortSignal): Promise<Pelican> {
  if (demoMode) return demoPelican()
  return normalize(await requestData<Pelican>(`/pelicans/${userId}`, { signal }, true))
}

/** 给自己的鹈鹕改名、换配饰。 */
export async function savePelican(change: { name: string | null; wearing: AccessoryKey[] }): Promise<Pelican> {
  if (demoMode) {
    sessionStorage.setItem(demoKey, JSON.stringify(change))
    return demoPelican()
  }
  return normalize(await requestData<Pelican>('/pelicans/me', { method: 'PUT', data: change }, true))
}

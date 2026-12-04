import type { Book } from './catalog'
import { fishKinds, isFishKind, type FishKind } from './fish'

/** 鳞色：金鳞 9 分以上、银鳞 8 分以上，其余是青鳞。 */
export type Rarity = 'GOLD' | 'SILVER' | 'COMMON'

export const rarityLabels: Record<Rarity, string> = {
  GOLD: '金鳞',
  SILVER: '银鳞',
  COMMON: '青鳞',
}

export interface LakeCatch {
  book: Book
  rarity: Rarity
  /** 与读者口味重合的标签，按口味权重排列。 */
  matchedTags: string[]
  /** 读者有评分或书架记录时为 true，否则是按口碑随机捞的。 */
  personalized: boolean
  /** 这本书已经在读者书架上（湖里的新书都捞过一遍之后才会出现）。 */
  onShelf: boolean
}

/** 书湖里的一条鱼：一本读过的书。 */
export interface LakeFish {
  bookId: string
  title: string
  author?: string | null
  /** 标记为「读过」的时间，ISO 本地时间。 */
  readAt: string
  /** 读者自己的评分 1-10，没评过为 null。 */
  score: number | null
  /** 当前站内平均评分，暂无评分时为 null。 */
  averageScore: number | null
  tags: string[]
  /** 鱼的造型：入池时由后端随机选定并保存，以后不变。 */
  kind?: FishKind | null
}

export const otherCategory = '其他'

/** 一条鱼的类型取图书的第一个标签。 */
export function fishCategory(fish: Pick<LakeFish, 'tags'>) {
  return fish.tags[0] ?? otherCategory
}

// 鱼的颜色：常见标签固定配色，其余标签按名字散列到同一组颜色里。
// 这些颜色在浅色和深色湖水上都看得清，鱼身另有深色描边。
const fixedColors: Record<string, string> = {
  科幻: '#5ec8ff',
  推理: '#b39dfa',
  奇幻: '#f48fb1',
  外国文学: '#fad03e',
  中国文学: '#ff8a65',
  网络文学: '#7ed39a',
  历史: '#e0a96d',
  哲学: '#c5e1a5',
  [otherCategory]: '#dfe7ea',
}
const spareColors = ['#ffb74d', '#80deea', '#ce93d8', '#aed581', '#ff8a80', '#90caf9', '#ffe082', '#bcaaa4']

export function categoryColor(category: string) {
  const fixed = fixedColors[category]
  if (fixed) return fixed
  let hash = 0
  for (const char of category) hash = (hash * 31 + char.codePointAt(0)!) >>> 0
  return spareColors[hash % spareColors.length]
}

/** 由字符串得到 0-1 之间稳定的伪随机数，用来固定每条鱼在湖里的位置。 */
export function seeded(text: string, salt = 0) {
  let hash = 2166136261 ^ salt
  for (const char of text) {
    hash ^= char.codePointAt(0)!
    hash = Math.imul(hash, 16777619)
  }
  hash ^= hash >>> 15
  hash = Math.imul(hash, 2246822507)
  hash ^= hash >>> 13
  return (hash >>> 0) / 4294967296
}

/**
 * 书湖里这条鱼的造型。后端保存了就用保存的；演示模式或旧后端没有返回时，
 * 按读者和书算一个固定的鱼种，刷新后也不会变。
 */
export function fishKindOf(fish: Pick<LakeFish, 'bookId' | 'kind'>, reader = ''): FishKind {
  if (isFishKind(fish.kind)) return fish.kind
  return fishKinds[Math.floor(seeded(`${reader}:${fish.bookId}`, 7) * fishKinds.length)]
}

export function readYear(fish: LakeFish) {
  return Number(fish.readAt.slice(0, 4))
}

export function readMonth(fish: LakeFish) {
  return Number(fish.readAt.slice(5, 7))
}

/** 鹈鹕伙伴：每位读者一只，跟着读过的书长大，用阅读里程碑解锁小配饰。 */

export interface PelicanStats {
  /** 标记为「读过」的书 */
  booksRead: number
  /** 写过的书评（不含回复） */
  reviews: number
  /** 公开书单 */
  publicLists: number
  /** 读过的书涉及的不同标签 */
  tagKinds: number
  /** 在夜里（22 点到 5 点）标记读过的书 */
  nightReads: number
}

export interface Pelican {
  userId: string
  /** 读者给鹈鹕起的名字，没起过为 null */
  name: string | null
  /** 正戴着的配饰 */
  wearing: AccessoryKey[]
  stats: PelicanStats
}

export type StageKey = 'EGG' | 'CHICK' | 'JUVENILE' | 'ADULT' | 'ELDER'

export interface Stage {
  key: StageKey
  label: string
  /** 读过多少本进入这个阶段 */
  from: number
  line: string
}

// 阈值与后端 PelicanController 保持一致
export const stages: Stage[] = [
  { key: 'EGG', label: '湖边的一枚蛋', from: 0, line: '读完第一本书，它就会破壳。' },
  { key: 'CHICK', label: '毛球雏鸟', from: 1, line: '刚破壳，毛茸茸的，喜欢跟着书页晃。' },
  { key: 'JUVENILE', label: '学飞的少年', from: 5, line: '翅膀硬了一点，开始在湖面上扑腾。' },
  { key: 'ADULT', label: '捕鱼好手', from: 15, line: '喉囊能装下好几本书，一个猛子就能捞到好鱼。' },
  { key: 'ELDER', label: '湖畔长老', from: 40, line: '读过的书比湖里的鱼还多，头顶长出了冠羽。' },
]

export type AccessoryKey = 'scarf' | 'glasses' | 'hat' | 'lantern' | 'feather' | 'satchel' | 'crown'
export type AccessorySlot = 'head' | 'face' | 'neck' | 'hold' | 'body' | 'tail'

export interface Accessory {
  key: AccessoryKey
  name: string
  slot: AccessorySlot
  /** 解锁条件 */
  goal: string
  stat: keyof PelicanStats
  need: number
}

// 解锁条件与后端 PelicanController 保持一致；同一个部位一次只能戴一件
export const accessories: Accessory[] = [
  { key: 'scarf', name: '湖蓝围巾', slot: 'neck', goal: '读完 3 本书', stat: 'booksRead', need: 3 },
  { key: 'glasses', name: '圆框眼镜', slot: 'face', goal: '读完 10 本书', stat: 'booksRead', need: 10 },
  { key: 'hat', name: '渔夫帽', slot: 'head', goal: '写下 5 条书评', stat: 'reviews', need: 5 },
  { key: 'lantern', name: '夜读灯笼', slot: 'hold', goal: '在夜里（22 点到 5 点）读完一本书', stat: 'nightReads', need: 1 },
  { key: 'feather', name: '彩色尾羽', slot: 'tail', goal: '读过 5 种不同标签的书', stat: 'tagKinds', need: 5 },
  { key: 'satchel', name: '小书包', slot: 'body', goal: '分享 1 个公开书单', stat: 'publicLists', need: 1 },
  { key: 'crown', name: '芦苇花冠', slot: 'head', goal: '读完 50 本书', stat: 'booksRead', need: 50 },
]

export const defaultPelicanName = '小鹈'
export const pelicanNameLimit = 8

export function stageOf(stats: PelicanStats): Stage {
  return [...stages].reverse().find(stage => stats.booksRead >= stage.from) ?? stages[0]
}

export function nextStage(stats: PelicanStats): Stage | undefined {
  return stages.find(stage => stage.from > stats.booksRead)
}

export function unlocked(accessory: Accessory, stats: PelicanStats) {
  return stats[accessory.stat] >= accessory.need
}

/** 换上一件配饰：同部位的旧配饰会被换下。 */
export function wear(current: AccessoryKey[], key: AccessoryKey): AccessoryKey[] {
  const slot = accessories.find(item => item.key === key)?.slot
  return [...current.filter(item => accessories.find(a => a.key === item)?.slot !== slot), key]
}

/** 只留下已解锁、部位不冲突的配饰（后端做同样的检查）。 */
export function validWearing(wearing: string[], stats: PelicanStats): AccessoryKey[] {
  let result: AccessoryKey[] = []
  for (const key of wearing) {
    const accessory = accessories.find(item => item.key === key)
    if (accessory && unlocked(accessory, stats) && !result.includes(accessory.key)) result = wear(result, accessory.key)
  }
  return result
}

/** 刚读完一本书后，鹈鹕有没有长大或解锁新配饰；没有时返回 undefined。 */
export function readMilestone(stats: PelicanStats, now = new Date()): string | undefined {
  const news: string[] = []
  const stage = stages.find(item => item.from === stats.booksRead && item.key !== 'EGG')
  if (stage) news.push(stage.key === 'CHICK' ? '你的鹈鹕破壳了' : `你的鹈鹕长成了${stage.label}`)
  for (const accessory of accessories) {
    if (accessory.stat === 'booksRead' && accessory.need === stats.booksRead) news.push(`解锁了${accessory.name}`)
  }
  const hour = now.getHours()
  if (stats.nightReads === 1 && (hour >= 22 || hour < 5)) news.push('解锁了夜读灯笼')
  return news.length ? `${news.join('，')}！` : undefined
}

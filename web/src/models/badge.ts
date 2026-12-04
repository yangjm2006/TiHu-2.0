/**
 * 湖畔成就徽章：和鹈鹕的配饰错开，奖励读书的节奏、时辰，以及在湖边和别人的交流。
 * 门槛与后端 BadgeController 保持一致；达成后不会再收回。
 */

export type BadgeKey =
  | 'ten_fish' | 'cross_current' | 'four_seasons' | 'every_week'
  | 'dawn_mist' | 'midnight'
  | 'echo' | 'scales' | 'school' | 'full_creel'
  | 'first_bottle' | 'postman'

export interface BadgeState {
  key: BadgeKey
  progress: number
  need: number
  earned: boolean
  earnedAt: string | null
  /** 刚得到、自己还没在徽章墙上看过 */
  fresh: boolean
}

export interface BadgeWall {
  userId: string
  badges: BadgeState[]
}

export type BadgeGroup = 'rhythm' | 'hours' | 'lakeside' | 'bottle'

export interface BadgeInfo {
  key: BadgeKey
  name: string
  group: BadgeGroup
  /** 怎么得到 */
  goal: string
  /** 得到之后的一句话 */
  line: string
  need: number
  /** 圆章中间的小图，24×24 */
  icon: string
  /** 圆章底色：取湖畔配色里的几种 */
  tone: 'sky' | 'sun' | 'reed' | 'dusk' | 'night' | 'bloom'
}

export const badgeGroups: Record<BadgeGroup, string> = {
  rhythm: '读书的节奏',
  hours: '湖边的时辰',
  lakeside: '湖畔往来',
  bottle: '漂流瓶',
}

export const badges: BadgeInfo[] = [
  {
    key: 'ten_fish', name: '十鱼渔夫', group: 'rhythm', need: 10, tone: 'sky',
    goal: '同一个月里读完 10 本书',
    line: '一个月，十条鱼，鱼篓沉甸甸的。',
    icon: 'M3 12 Q8 6 14 9 L20 6 V18 L14 15 Q8 18 3 12 Z M7 11.5 h.1',
  },
  {
    key: 'cross_current', name: '跨界洄游', group: 'rhythm', need: 5, tone: 'bloom',
    goal: '连着读完 5 本书，彼此没有相同的标签',
    line: '从一片水域游到另一片，哪里都不陌生。',
    icon: 'M4 16 Q8 8 12 12 Q16 16 20 8 M16 8 H20 V12',
  },
  {
    key: 'four_seasons', name: '四季垂钓', group: 'rhythm', need: 4, tone: 'reed',
    goal: '春、夏、秋、冬都读完过书',
    line: '湖水结冰又解冻，你一直坐在岸边。',
    icon: 'M12 3 V21 M3 12 H21 M6 6 L18 18 M18 6 L6 18',
  },
  {
    key: 'every_week', name: '周周有鱼', group: 'rhythm', need: 4, tone: 'sun',
    goal: '连续 4 周，每周都读完至少一本',
    line: '每周都来湖边，鱼都认得你了。',
    icon: 'M4 6 H20 V20 H4 Z M4 10 H20 M8 3 V7 M16 3 V7 M8 14 l2 2 l4 -4',
  },
  {
    key: 'dawn_mist', name: '晨雾早读', group: 'hours', need: 1, tone: 'dusk',
    goal: '清晨 5 点到 7 点读完一本书',
    line: '雾还没散，书已经读完了。',
    icon: 'M5 15 a7 7 0 0 1 14 0 M2 15 H22 M5 19 H19 M12 4 V6 M5 8 l1.5 1.5 M19 8 l-1.5 1.5',
  },
  {
    key: 'midnight', name: '深夜垂钓', group: 'hours', need: 3, tone: 'night',
    goal: '凌晨 0 点到 4 点之间读完 3 本书',
    line: '整片湖都睡了，只有你的灯还亮着。',
    icon: 'M15 4 a8 8 0 1 0 5 13 a6.5 6.5 0 0 1 -5 -13 Z M5 5 h.1 M8 3 h.1',
  },
  {
    key: 'echo', name: '湖畔回声', group: 'lakeside', need: 10, tone: 'sky',
    goal: '写的书评一共收到 10 个赞',
    line: '你说的话在湖面上荡开了。',
    icon: 'M12 12 h.1 M8 8 a6 6 0 0 0 0 8 M16 8 a6 6 0 0 1 0 8 M5 5 a10 10 0 0 0 0 14 M19 5 a10 10 0 0 1 0 14',
  },
  {
    key: 'scales', name: '秤鱼人', group: 'lakeside', need: 20, tone: 'sun',
    goal: '给 20 本书打过分',
    line: '每条鱼都过了秤，心里有本账。',
    icon: 'M12 3 V19 M5 7 H19 M5 7 L2 13 H8 Z M19 7 L16 13 H22 Z M8 20 H16',
  },
  {
    key: 'school', name: '鱼群相随', group: 'lakeside', need: 5, tone: 'bloom',
    goal: '被 5 位读者关注',
    line: '你游到哪里，身后都跟着一群鱼。',
    icon: 'M3 9 Q6 6 9 9 Q6 12 3 9 Z M9 9 L11 7.5 V10.5 Z M10 16 Q13 13 16 16 Q13 19 10 16 Z M16 16 L18 14.5 V17.5 Z M13 6 Q16 3 19 6 Q16 9 13 6 Z M19 6 L21 4.5 V7.5 Z',
  },
  {
    key: 'full_creel', name: '满篓而归', group: 'lakeside', need: 10, tone: 'reed',
    goal: '一个书单里收进 10 本书',
    line: '鱼篓装满了，提回家的路都是香的。',
    icon: 'M5 9 H19 L17 20 H7 Z M8 9 Q8 4 12 4 Q16 4 16 9 M7 13 H17 M8 16.5 H16',
  },
  {
    key: 'first_bottle', name: '投瓶问湖', group: 'bottle', need: 1, tone: 'sky',
    goal: '扔出第一个漂流瓶',
    line: '一句话顺着水漂走了，不知道谁会捡到。',
    icon: 'M10 3 H14 V6 L16 9 V19 Q16 21 14 21 H10 Q8 21 8 19 V9 L10 6 Z M8 13 H16',
  },
  {
    key: 'postman', name: '湖上邮差', group: 'bottle', need: 5, tone: 'dusk',
    goal: '给 5 个漂流瓶回信',
    line: '捡到的瓶子，你都认真回了信。',
    icon: 'M3 7 H21 V18 H3 Z M3 7 L12 13 L21 7',
  },
]

export function badgeInfo(key: string) {
  return badges.find(item => item.key === key)
}

// 湖里的几种小鱼。全站所有画鱼的地方（首页跃出水面的鱼、鹈鹕捕鱼、我的书湖、年度长图、加载和页脚的小鱼）
// 都从这里取造型，保证同一种鱼到哪儿都长一个样。
//
// 坐标约定：40×20 的画布，鱼头朝左（x 小的一端），尾巴朝右，身体中线在 y = 10。
// 鱼要朝右游时由使用方水平翻转。背鳍、尾巴可以略微超出 0-20 的高度范围，画布需要 overflow: visible。

export type FishKind = 'minnow' | 'round' | 'dart' | 'angel' | 'goldfish' | 'striped'

export interface FishShape {
  name: string
  /** 画在鱼身后面的实心部分：尾巴和鳍，和鱼身同色。 */
  back: string[]
  /** 鱼身。 */
  body: string
  /** 只描边的细线：胸鳍、尾纹、侧线。 */
  lines: string[]
  /** 浅色条纹，粗描边。 */
  bands: string[]
  /** 眼睛：圆心 x、y 和半径。 */
  eye: [number, number, number]
}

export const fishShapes: Record<FishKind, FishShape> = {
  // 最早的那条小鱼：梭形身子、剪刀尾。
  minnow: {
    name: '小青鱼',
    back: ['M28 10 L38 3 L36 10 L38 17 Z'],
    body: 'M2 10 C8 2 22 1 29 10 C22 19 8 18 2 10 Z',
    lines: ['M14 10 Q18 15 22 10'],
    bands: [],
    eye: [8, 9, 1.5],
  },
  // 圆滚滚的胖头鱼，小圆扇尾。
  round: {
    name: '胖头鱼',
    back: [
      'M26 10 C29.5 6 33.5 4.5 36.5 5 C35 8 35 12 36.5 15 C33.5 15.5 29.5 14 26 10 Z',
      'M10.5 3.2 Q15 -3.2 21.5 2.2 Z',
    ],
    body: 'M3 10 C3 3.5 9 1.5 15.5 1.5 C22.5 1.5 27 5.5 27 10 C27 14.5 22.5 18.5 15.5 18.5 C9 18.5 3 16.5 3 10 Z',
    lines: ['M11 11 Q14 15 18 11.5'],
    bands: [],
    eye: [8.5, 8.4, 1.9],
  },
  // 细长的飞梭鱼，深叉尾，背上一片小三角鳍。
  dart: {
    name: '飞梭鱼',
    back: ['M29 10 L39 2.5 L34.5 10 L39 17.5 Z', 'M15 6.6 L22 3.4 L23.5 7.3 Z'],
    body: 'M1 10 C6 5.5 20 5 30 10 C20 15 6 14.5 1 10 Z',
    lines: ['M9 10.5 Q17 11.8 25 10.4'],
    bands: [],
    eye: [5.6, 9.3, 1.3],
  },
  // 神仙鱼：身子短，上下两片长鳍像帆。
  angel: {
    name: '神仙鱼',
    back: [
      'M11 5 C14 0 20 -1.5 27 0.5 C23 3.5 22 6 23 8.5 Z',
      'M11 15 C14 20 20 21.5 27 19.5 C23 16.5 22 14 23 11.5 Z',
      'M24 10 L34 5 Q32 10 34 15 Z',
    ],
    body: 'M5 10 C8 4.5 16 2.5 25 10 C16 17.5 8 15.5 5 10 Z',
    lines: [],
    bands: ['M14.5 5.4 Q13.4 10 14.5 14.6'],
    eye: [9.2, 9.2, 1.5],
  },
  // 金鱼：圆身子拖着一条大大的裙尾。
  goldfish: {
    name: '小金鱼',
    back: [
      'M24 10 C28 4 33 0.5 39 1 C36 4.5 34.5 7.5 34 10 C34.5 12.5 36 15.5 39 19 C33 19.5 28 16 24 10 Z',
      'M9.5 4.2 Q13.5 -2.6 19.5 3.6 Z',
    ],
    body: 'M3 10 C3 4.5 9 2.5 15 3 C21 3.5 25 6.5 25 10 C25 13.5 21 16.5 15 17 C9 17.5 3 15.5 3 10 Z',
    lines: ['M27.5 10 Q31.5 8.6 35.5 5.2', 'M27.5 10 Q31.5 11.4 35.5 14.8'],
    bands: [],
    eye: [8, 8.8, 1.7],
  },
  // 斑纹鱼：两道浅色竖纹，小圆尾。
  striped: {
    name: '斑纹鱼',
    back: [
      'M27 10 C30 6 35 4.5 37.5 6 C36 8.5 36 11.5 37.5 14 C35 15.5 30 14 27 10 Z',
      'M10.5 4.6 Q15 -0.8 20.5 5.4 Z',
    ],
    body: 'M2 10 C5 3.5 17 2 28 10 C17 18 5 16.5 2 10 Z',
    lines: [],
    bands: ['M10 4.1 Q8.4 10 10 15.9', 'M19 5 Q17.6 10 19 15'],
    eye: [6.5, 9, 1.5],
  },
}

/** 所有鱼种，顺序固定。后端 LakeFishKinds.KINDS 必须与此一致。 */
export const fishKinds = Object.keys(fishShapes) as FishKind[]

export function isFishKind(value: unknown): value is FishKind {
  return typeof value === 'string' && value in fishShapes
}

/** 随便挑一种鱼：书湖以外的地方用。 */
export function randomFishKind(except?: FishKind): FishKind {
  const pool = except ? fishKinds.filter(kind => kind !== except) : fishKinds
  return pool[Math.floor(Math.random() * pool.length)]
}

/** 鱼的轮廓图（只有实心部分），用作 CSS mask。 */
export function fishMask(kind: FishKind) {
  const shape = fishShapes[kind]
  const paths = [...shape.back, shape.body].map(d => `<path d='${d}'/>`).join('')
  const svg = `<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 -2 40 24'>${paths}</svg>`
  return `url("data:image/svg+xml,${encodeURIComponent(svg)}")`
}

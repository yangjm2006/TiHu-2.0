// 「年度书湖」长图：用 Canvas 画一张 1080 宽的竖版长图。
// 只画文字、鱼和湖景，不画封面，避免跨域封面污染画布导致无法导出。
import { fishShapes, type FishKind } from '../models/fish'
import { categoryColor, fishCategory, fishKindOf, readMonth, seeded, type LakeFish } from '../models/lake'

interface PosterInput {
  reader: string
  /** null 表示全部年份 */
  year: number | null
  fish: LakeFish[]
}

const W = 1080
const PAD = 72
const INNER = W - PAD * 2
const C = {
  paper: '#f6fcfd',
  paper2: '#e6f5f9',
  paper3: '#d4ecf3',
  surface: '#fcfeff',
  ink: '#062437',
  ink2: '#284355',
  muted: '#4d6471',
  rule: '#cadde3',
  accent: '#006c95',
  sky: '#58d1e5',
  sun: '#fad03e',
  sunInk: '#2d1b00',
}
const DISPLAY = '"Songti SC", "STSong", "Noto Serif CJK SC", "Source Han Serif SC", serif'
const BODY = '"PingFang SC", "HarmonyOS Sans SC", "Hiragino Sans GB", "Microsoft YaHei", "Noto Sans CJK SC", "Noto Sans SC", sans-serif'

/** 每种鱼的 Path2D，第一次用到时再建。 */
const fishPaths = new Map<FishKind, { fills: Path2D[]; bands: Path2D[]; lines: Path2D[] }>()
function pathsOf(kind: FishKind) {
  let paths = fishPaths.get(kind)
  if (!paths) {
    const shape = fishShapes[kind]
    paths = {
      fills: [...shape.back, shape.body].map(d => new Path2D(d)),
      bands: shape.bands.map(d => new Path2D(d)),
      lines: shape.lines.map(d => new Path2D(d)),
    }
    fishPaths.set(kind, paths)
  }
  return paths
}

function font(size: number, weight = 400, family = BODY) {
  return `${weight} ${size}px ${family}`
}

/** 画一条朝左的鱼（flip 时朝右），(x, y) 是鱼身中心，size 是鱼的长度。造型见 models/fish.ts。 */
function drawFish(ctx: CanvasRenderingContext2D, x: number, y: number, size: number, color: string, kind: FishKind, flip = false) {
  const scale = size / 40
  const { fills, bands, lines } = pathsOf(kind)
  const [eyeX, eyeY, eyeR] = fishShapes[kind].eye
  ctx.save()
  ctx.translate(x, y)
  ctx.scale(flip ? -scale : scale, scale)
  ctx.translate(-20, -10)
  ctx.fillStyle = color
  ctx.strokeStyle = 'rgba(6, 36, 55, .55)'
  ctx.lineWidth = 1.2
  ctx.lineJoin = 'round'
  ctx.lineCap = 'round'
  const body = fills[fills.length - 1]
  for (const path of fills) {
    ctx.fill(path)
    // 有条纹的鱼，鱼身描边留到条纹之后再画
    if (path !== body || !bands.length) ctx.stroke(path)
  }
  if (bands.length) {
    // 条纹裁在鱼身里面，再画鱼身描边盖住条纹的端头
    ctx.save()
    ctx.clip(body)
    ctx.strokeStyle = 'rgba(255, 255, 255, .82)'
    ctx.lineWidth = 2.4
    for (const path of bands) ctx.stroke(path)
    ctx.restore()
    ctx.stroke(body)
  }
  ctx.strokeStyle = 'rgba(6, 36, 55, .4)'
  ctx.lineWidth = 1.2
  for (const path of lines) ctx.stroke(path)
  ctx.fillStyle = C.ink
  ctx.beginPath()
  ctx.arc(eyeX, eyeY, eyeR, 0, Math.PI * 2)
  ctx.fill()
  ctx.restore()
}

function drawPelican(ctx: CanvasRenderingContext2D, x: number, y: number, width: number) {
  const scale = width / 120
  ctx.save()
  ctx.translate(x, y)
  ctx.scale(scale, scale)
  ctx.fillStyle = '#d9eef4'
  ctx.fill(new Path2D('M54 22 Q44 4 22 1 Q36 12 44 24 Z'))
  ctx.fillStyle = C.surface
  ctx.beginPath()
  ctx.ellipse(58, 26, 22, 7.5, 0, 0, Math.PI * 2)
  ctx.fill()
  ctx.fill(new Path2D('M36 25 L26 28 L36 30 Z'))
  ctx.beginPath()
  ctx.arc(82, 20, 5.2, 0, Math.PI * 2)
  ctx.fill()
  ctx.fillStyle = C.sun
  ctx.fill(new Path2D('M86 18.5 L113 22.5 L111 24.6 L87 23 Z'))
  ctx.fillStyle = '#e6be36'
  ctx.fill(new Path2D('M87 23 L111 24.6 C104 30 94 30 88 26.5 Z'))
  ctx.fillStyle = C.surface
  ctx.fill(new Path2D('M60 24 Q52 -2 28 -4 Q44 10 50 26 Z'))
  ctx.restore()
}

function roundRect(ctx: CanvasRenderingContext2D, x: number, y: number, w: number, h: number, r: number) {
  ctx.beginPath()
  ctx.roundRect(x, y, w, h, r)
}

/** 按字宽折行；tokens 尽量整体放在同一行（书名不从中间断开，除非一行放不下）。 */
function wrapTokens(ctx: CanvasRenderingContext2D, tokens: string[], maxWidth: number, gap: string) {
  const lines: string[] = []
  let line = ''
  for (const token of tokens) {
    const next = line ? line + gap + token : token
    if (ctx.measureText(next).width <= maxWidth) {
      line = next
      continue
    }
    if (line) lines.push(line)
    line = ''
    // 单个 token 比一行还宽时按字断开
    for (const char of Array.from(token)) {
      if (ctx.measureText(line + char).width > maxWidth && line) {
        lines.push(line)
        line = ''
      }
      line += char
    }
  }
  if (line) lines.push(line)
  return lines
}

/** 图例里每个「小鱼 + 类型 + 数量」的位置，量高度和真正绘制共用一套排法。 */
function layoutChips(ctx: CanvasRenderingContext2D, categories: [string, number][]) {
  const chips: { name: string; text: string; x: number; row: number }[] = []
  let x = PAD
  let row = 0
  for (const [name, count] of categories) {
    const text = `${name} ${count}`
    const width = 40 + ctx.measureText(text).width
    if (x + width > PAD + INNER && x > PAD) {
      x = PAD
      row++
    }
    chips.push({ name, text, x, row })
    x += width + 36
  }
  return chips.length ? chips : [{ name: '', text: '', x: PAD, row: 0 }]
}

function loadLogo(): Promise<HTMLImageElement | null> {
  return new Promise(resolve => {
    const image = new Image()
    image.onload = () => resolve(image)
    image.onerror = () => resolve(null)
    image.src = `${import.meta.env.BASE_URL}tihu-logo.svg`
  })
}

function summarize(fish: LakeFish[], year: number | null) {
  const categories = new Map<string, number>()
  for (const item of fish) categories.set(fishCategory(item), (categories.get(fishCategory(item)) ?? 0) + 1)
  const sortedCategories = [...categories].sort((a, b) => b[1] - a[1])

  const groups = new Map<string, LakeFish[]>()
  for (const item of fish) {
    const key = item.readAt.slice(0, 7)
    groups.set(key, [...groups.get(key) ?? [], item])
  }
  const months = [...groups].map(([key, books]) => ({
    label: year == null ? `${key.slice(2, 4)}年${Number(key.slice(5))}月` : `${Number(key.slice(5))} 月`,
    books,
  }))

  let busiest: { label: string; count: number } | null = null
  if (year != null) {
    const counts = new Array<number>(13).fill(0)
    for (const item of fish) counts[readMonth(item)]++
    const month = counts.indexOf(Math.max(...counts))
    busiest = { label: `${month} 月`, count: counts[month] }
  } else {
    const years = new Map<string, number>()
    for (const item of fish) years.set(item.readAt.slice(0, 4), (years.get(item.readAt.slice(0, 4)) ?? 0) + 1)
    const [label, count] = [...years].sort((a, b) => b[1] - a[1])[0]
    busiest = { label: `${label} 年`, count }
  }

  const favorite = fish.filter(item => item.score != null).sort((a, b) => b.score! - a.score!)[0] ?? null
  return { categories: sortedCategories, months, busiest, favorite }
}

export async function drawLakePoster({ reader, year, fish }: PosterInput): Promise<Blob> {
  await document.fonts?.ready
  const logo = await loadLogo()
  const { categories, months, busiest, favorite } = summarize(fish, year)
  /** 图例、统计卡里代表某个类型的小鱼：用这个类型最早游进湖里的那条鱼的造型。 */
  const kindOfCategory = (name: string) => {
    const first = fish.find(item => fishCategory(item) === name)
    return first ? fishKindOf(first) : 'minnow'
  }

  // 先在一张临时画布上量出时间线的高度，再确定长图总高。
  const measure = document.createElement('canvas').getContext('2d')!
  measure.font = font(30)
  const monthLabelWidth = year == null ? 150 : 96
  const listWidth = INNER - monthLabelWidth - 40
  const monthLines = months.map(group => wrapTokens(measure, group.books.map(item => `《${item.title}》`), listWidth - 44, ' '))

  const SKY = 560
  const LAKE = 600
  const STATS = 2 * 176 + 24 + 96
  measure.font = font(28, 600)
  const chipRows = layoutChips(measure, categories).at(-1)!.row + 1
  const LEGEND = 120 + 44 + chipRows * 52 + 40
  const TIMELINE = 120 + monthLines.reduce((sum, lines) => sum + Math.max(1, lines.length) * 48 + 28, 0)
  const FOOTER = 200
  const H = SKY + LAKE + STATS + LEGEND + TIMELINE + FOOTER

  const canvas = document.createElement('canvas')
  canvas.width = W
  canvas.height = H
  const ctx = canvas.getContext('2d')!
  ctx.textBaseline = 'alphabetic'

  // ---------- 天空与标题 ----------
  const sky = ctx.createLinearGradient(0, 0, 0, SKY)
  sky.addColorStop(0, C.paper)
  sky.addColorStop(.6, C.paper2)
  sky.addColorStop(1, C.paper3)
  ctx.fillStyle = sky
  ctx.fillRect(0, 0, W, H)

  // 向日葵太阳
  const sunX = W - 190
  const sunY = 170
  for (const [radius, alpha] of [[124, .08], [96, .18]] as const) {
    ctx.fillStyle = `rgba(250, 208, 62, ${alpha})`
    ctx.beginPath()
    ctx.arc(sunX, sunY, radius, 0, Math.PI * 2)
    ctx.fill()
  }
  ctx.fillStyle = C.sun
  ctx.beginPath()
  ctx.arc(sunX, sunY, 70, 0, Math.PI * 2)
  ctx.fill()

  if (logo) ctx.drawImage(logo, PAD, 64, 60, 60)
  ctx.fillStyle = C.ink
  ctx.font = font(34, 800)
  ctx.fillText('TiHu', PAD + 76, 106)
  ctx.fillStyle = C.accent
  ctx.font = font(30, 600)
  ctx.fillText('鹈鹕', PAD + 76 + ctx.measureText('TiHu ').width + 18, 106)

  ctx.fillStyle = C.ink2
  ctx.font = font(36, 500)
  const readerLine = `${Array.from(reader).slice(0, 12).join('')} 的`
  ctx.fillText(readerLine, PAD, 238)
  ctx.fillStyle = C.ink
  ctx.font = font(year == null ? 104 : 112, 800, DISPLAY)
  ctx.fillText(year == null ? '我的书湖' : `${year} 年度书湖`, PAD - 4, 362)

  ctx.font = font(36, 500)
  const lead = year == null ? '湖里一共游着 ' : '这一年，湖里游进了 '
  ctx.fillStyle = C.ink2
  ctx.fillText(lead, PAD, 448)
  let cursor = PAD + ctx.measureText(lead).width
  ctx.fillStyle = C.accent
  ctx.font = font(52, 800)
  ctx.fillText(String(fish.length), cursor, 450)
  cursor += ctx.measureText(String(fish.length)).width
  ctx.fillStyle = C.ink2
  ctx.font = font(36, 500)
  ctx.fillText(' 条鱼', cursor, 448)

  drawPelican(ctx, W - 360, SKY - 150, 150)

  // ---------- 湖 ----------
  const lakeTop = SKY
  ctx.fillStyle = '#bfe3ec'
  ctx.beginPath()
  ctx.moveTo(0, lakeTop - 10)
  ctx.bezierCurveTo(200, lakeTop - 46, 380, lakeTop - 24, 560, lakeTop - 18)
  ctx.bezierCurveTo(760, lakeTop - 12, 900, lakeTop - 48, W, lakeTop - 28)
  ctx.lineTo(W, lakeTop + 40)
  ctx.lineTo(0, lakeTop + 40)
  ctx.fill()

  const water = ctx.createLinearGradient(0, lakeTop, 0, lakeTop + LAKE)
  water.addColorStop(0, '#9fe0ec')
  water.addColorStop(.35, '#4cbcd8')
  water.addColorStop(1, '#0d5f82')
  ctx.fillStyle = water
  ctx.beginPath()
  ctx.moveTo(0, lakeTop + 14)
  for (let x = 0; x <= W; x += 90) {
    ctx.quadraticCurveTo(x + 45, lakeTop + (x / 90 % 2 ? 24 : 2), x + 90, lakeTop + 14)
  }
  ctx.lineTo(W, lakeTop + LAKE)
  ctx.lineTo(0, lakeTop + LAKE)
  ctx.fill()

  // 水面的光
  ctx.strokeStyle = 'rgba(252, 254, 255, .35)'
  ctx.lineWidth = 3
  ctx.lineCap = 'round'
  for (let i = 0; i < 9; i++) {
    const y = lakeTop + 60 + i * 58
    const x = 80 + seeded(`light-${i}`) * (W - 300)
    const length = 60 + seeded(`light-${i}`, 7) * 120
    ctx.beginPath()
    ctx.moveTo(x, y)
    ctx.quadraticCurveTo(x + length / 2, y - 6, x + length, y)
    ctx.stroke()
  }

  // 鱼：数量多时缩小，位置由书 ID 决定，和页面上的湖一致
  const crowd = Math.min(1, Math.sqrt(48 / Math.max(fish.length, 1)))
  const sorted = [...fish].sort((a, b) => seeded(a.bookId, 2) - seeded(b.bookId, 2))
  for (const item of sorted) {
    const size = (44 + (item.score ?? 6) * 4.4) * Math.max(crowd, .5)
    const x = 70 + seeded(item.bookId, 1) * (W - 160)
    const y = lakeTop + 90 + seeded(item.bookId, 2) * (LAKE - 170)
    drawFish(ctx, x, y, size, categoryColor(fishCategory(item)), fishKindOf(item), seeded(item.bookId, 6) > .5)
  }

  // 芦苇
  ctx.strokeStyle = 'rgba(6, 36, 55, .55)'
  ctx.lineWidth = 4
  for (const [x, h, tilt] of [[40, 230, -6], [62, 290, 4], [84, 200, 9], [W - 96, 250, -7], [W - 70, 300, 3], [W - 46, 210, 8]]) {
    const base = lakeTop + LAKE
    ctx.beginPath()
    ctx.moveTo(x, base)
    ctx.quadraticCurveTo(x + tilt, base - h / 2, x + tilt * 2, base - h)
    ctx.stroke()
    ctx.fillStyle = '#8a6a1e'
    roundRect(ctx, x + tilt * 2 - 6, base - h - 8, 12, 44, 6)
    ctx.fill()
  }

  // ---------- 数字 ----------
  let y = lakeTop + LAKE + 72
  ctx.fillStyle = C.paper
  ctx.fillRect(0, lakeTop + LAKE, W, H - lakeTop - LAKE)

  const cards: { label: string; value: string; note: string; color?: string; kind?: FishKind }[] = [
    { label: year == null ? '读完的书' : '这一年读完', value: `${fish.length} 本`, note: `平均每月 ${(fish.length / (year == null ? Math.max(1, months.length) : (year === new Date().getFullYear() ? new Date().getMonth() + 1 : 12))).toFixed(1)} 本` },
    { label: '最常见的鱼', value: categories[0]?.[0] ?? '—', note: categories[0] ? `${categories[0][1]} 本` : '', color: categories[0] ? categoryColor(categories[0][0]) : undefined, kind: categories[0] ? kindOfCategory(categories[0][0]) : undefined },
    { label: year == null ? '读得最多的一年' : '最热闹的月份', value: busiest?.label ?? '—', note: busiest ? `读完 ${busiest.count} 本` : '' },
    favorite
      ? { label: '打分最高', value: `《${favorite.title}》`, note: `${favorite.score} 分` }
      : { label: '类型数', value: `${categories.length} 种`, note: '颜色越多，湖越热闹' },
  ]
  const cardW = (INNER - 24) / 2
  cards.forEach((card, index) => {
    const x = PAD + (index % 2) * (cardW + 24)
    const top = y + Math.floor(index / 2) * (176 + 24)
    ctx.fillStyle = C.surface
    roundRect(ctx, x, top, cardW, 176, 24)
    ctx.fill()
    ctx.strokeStyle = C.rule
    ctx.lineWidth = 2
    ctx.stroke()
    ctx.fillStyle = C.muted
    ctx.font = font(26, 500)
    ctx.fillText(card.label, x + 32, top + 52)
    let valueX = x + 32
    if (card.color) {
      drawFish(ctx, valueX + 26, top + 104, 52, card.color, card.kind ?? 'minnow')
      valueX += 66
    }
    ctx.fillStyle = C.ink
    let size = 48
    ctx.font = font(size, 800, DISPLAY)
    while (ctx.measureText(card.value).width > cardW - (valueX - x) - 32 && size > 26) {
      size -= 2
      ctx.font = font(size, 800, DISPLAY)
    }
    ctx.fillText(card.value, valueX, top + 120)
    ctx.fillStyle = C.accent
    ctx.font = font(24, 600)
    ctx.fillText(card.note, x + 32, top + 156)
  })
  y += STATS - 24

  // ---------- 类型 ----------
  ctx.fillStyle = C.ink
  ctx.font = font(40, 800, DISPLAY)
  ctx.fillText('湖里的鱼', PAD, y + 40)
  y += 76
  let barX = PAD
  categories.forEach(([name, count], index) => {
    const width = INNER * count / fish.length
    ctx.fillStyle = categoryColor(name)
    ctx.save()
    roundRect(ctx, PAD, y, INNER, 30, 15)
    ctx.clip()
    ctx.fillRect(barX, y, width + (index === categories.length - 1 ? 1 : 0), 30)
    ctx.restore()
    barX += width
  })
  ctx.strokeStyle = 'rgba(6, 36, 55, .25)'
  ctx.lineWidth = 2
  roundRect(ctx, PAD, y, INNER, 30, 15)
  ctx.stroke()
  y += 44 + 40

  ctx.font = font(28, 600)
  for (const chip of layoutChips(ctx, categories)) {
    const chipY = y + chip.row * 52
    drawFish(ctx, chip.x + 14, chipY - 9, 30, categoryColor(chip.name), kindOfCategory(chip.name))
    ctx.fillStyle = C.ink2
    ctx.fillText(chip.text, chip.x + 40, chipY)
  }
  y += chipRows * 52 + 40

  // ---------- 时间线 ----------
  ctx.fillStyle = C.ink
  ctx.font = font(40, 800, DISPLAY)
  ctx.fillText('游进来的顺序', PAD, y + 40)
  y += 108
  months.forEach((group, index) => {
    const lines = monthLines[index]
    ctx.fillStyle = C.accent
    ctx.font = font(30, 800)
    ctx.fillText(group.label, PAD, y)
    // 每个月一条小鱼，颜色取这个月读得最多的类型
    const counts = new Map<string, number>()
    for (const item of group.books) counts.set(fishCategory(item), (counts.get(fishCategory(item)) ?? 0) + 1)
    const top = [...counts].sort((a, b) => b[1] - a[1])[0][0]
    const leader = group.books.find(item => fishCategory(item) === top)!
    drawFish(ctx, PAD + monthLabelWidth + 18, y - 10, 34, categoryColor(top), fishKindOf(leader))
    ctx.fillStyle = C.ink
    ctx.font = font(30)
    lines.forEach((line, lineIndex) => ctx.fillText(line, PAD + monthLabelWidth + 44, y + lineIndex * 48))
    y += Math.max(1, lines.length) * 48 + 28
  })

  // ---------- 页脚 ----------
  y = H - FOOTER + 40
  ctx.strokeStyle = C.rule
  ctx.lineWidth = 2
  ctx.beginPath()
  ctx.moveTo(PAD, y)
  ctx.lineTo(W - PAD, y)
  ctx.stroke()
  if (logo) ctx.drawImage(logo, PAD, y + 40, 52, 52)
  ctx.fillStyle = C.ink
  ctx.font = font(30, 700)
  ctx.fillText('TiHu 鹈鹕 · 湖畔的共享书房', PAD + 68, y + 78)
  ctx.fillStyle = C.muted
  ctx.font = font(24)
  const today = new Date()
  const stamp = `${today.getFullYear()}.${String(today.getMonth() + 1).padStart(2, '0')}.${String(today.getDate()).padStart(2, '0')} 捞起`
  ctx.fillText(stamp, W - PAD - ctx.measureText(stamp).width, y + 78)

  return new Promise((resolve, reject) => {
    canvas.toBlob(blob => blob ? resolve(blob) : reject(new Error('浏览器没能导出图片')), 'image/png')
  })
}

import { pageSize, type Book, type BookDetail, type BookFilters, type BookPage } from '../models/catalog'

export const demoCatalog: Book[] = [
  { id: '2059102271827546113', title: '诡秘之主', author: '爱潜水的乌贼', cover: 'mysteries.jpeg', tags: ['奇幻', '网络文学'], description: '在蒸汽与机械并存的异世界，克莱恩从一桩神秘事件出发，逐步揭开城市和时代的隐秘。' },
  { id: '2059102551147220993', title: '小王子', author: '安托万·德·圣-埃克苏佩里', cover: 'little-prince.jpeg', tags: ['外国文学'], description: '来自一颗小行星的孩子踏上旅途，与飞行员相遇，讲起玫瑰、狐狸和他走过的星球。' },
  { id: '2059103088429174786', title: '白夜行', author: '东野圭吾', cover: 'white-night.jpeg', tags: ['推理', '外国文学'], description: '一桩旧案将两个人的命运连在一起，随着时间推移，他们身边的事件逐渐显露出联系。' },
  { id: '2059103252938166274', title: '平凡的世界', author: '路遥', cover: 'ordinary-world.jpeg', tags: ['中国文学'], description: '故事跟随孙少安、孙少平兄弟，看他们如何在乡村与城市之间寻找自己的生活。' },
  { id: '2059104271768162305', title: '局外人', author: '阿尔贝·加缪', cover: 'stranger.jpeg', tags: ['外国文学'], description: '默尔索因一次枪击被送上法庭。他的言行和他人的审视，让故事触及荒诞与社会规范。' },
  { id: '2059127706414153730', title: '三体', author: '刘慈欣', cover: 'three-body.jpeg', tags: ['科幻', '中国文学'], description: '一连串异常现象将科学家引向一个陌生文明，也让地球面对远超预期的选择。' },
  { id: '2059103733483769858', title: '围城', author: '钱锺书', tags: ['中国文学'], description: '方鸿渐归国后的求职、友谊与婚恋构成一幅充满讽刺意味的知识分子群像。' },
  { id: '2059104115752636417', title: '1984', author: '乔治·奥威尔', tags: ['科幻', '外国文学'], description: '在一个监视无处不在的社会，温斯顿试着保存记忆，并思考真实能否被掌控。' },
  { id: '2059104550999756801', title: '东方快车谋杀案', author: '阿加莎·克里斯蒂', tags: ['推理', '外国文学'], description: '一列被积雪困住的火车成了密闭的案发现场，波洛从乘客的证词中寻找矛盾。' },
  { id: '2060328959701848066', title: '庆余年', author: '猫腻', tags: ['奇幻', '网络文学'], description: '范闲从一个海边小城来到京都，在家族、朝堂和自己的身世之间寻找答案。' },
].map((book, index) => ({
  ...book,
  cover: book.cover ? `${import.meta.env.BASE_URL}demo-covers/${book.cover}` : null,
  averageScore: index % 2 ? 8 : 9,
  ratingCount: 12 + index,
}))

export const demoTags = [...new Set(demoCatalog.flatMap(book => book.tags ?? []))]

export function demoBooks({ keyword, tag, sort, page }: BookFilters): BookPage {
  const needle = keyword.toLowerCase()
  const matches = demoCatalog.filter(book =>
    (book.title.toLowerCase().includes(needle) || !!book.author?.toLowerCase().includes(needle))
      && (!tag || book.tags?.includes(tag)),
  )
  if (sort === 'title_asc') matches.sort((a, b) => a.title.localeCompare(b.title, 'zh-CN'))
  if (sort === 'rating_desc') matches.sort((a, b) => (b.averageScore ?? 0) - (a.averageScore ?? 0))

  return {
    records: matches.slice((page - 1) * pageSize, page * pageSize),
    total: matches.length,
    pages: Math.ceil(matches.length / pageSize),
  }
}

export function demoRatingAverage(book: Book, score: number | null): number | null {
  const count = book.ratingCount ?? 0
  if (score == null) return count ? book.averageScore ?? null : null
  return ((book.averageScore ?? 0) * count + score) / (count + 1)
}

export function demoDetail(id: string): BookDetail {
  const book = demoCatalog.find(item => item.id === id)
  if (!book) throw new Error('图书不存在。')

  return {
    bookInfo: book,
    favoriteCount: 7,
    ratings: {
      avgScore: book.averageScore ?? null,
      ratingCount: book.ratingCount ?? 0,
      distribution: { [book.averageScore ?? 0]: book.ratingCount ?? 0 },
    },
  }
}

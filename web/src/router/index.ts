import { createRouter, createWebHashHistory } from 'vue-router'
import { pinia } from '../stores'
import { useSession } from '../stores/session'

export const router = createRouter({
  history: createWebHashHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', name: 'home', component: () => import('../views/Home.vue'), meta: { title: '首页' } },
    { path: '/catalog', name: 'catalog', component: () => import('../views/BookCatalog.vue'), meta: { title: '图书广场' } },
    {
      path: '/discussion', name: 'discussion',
      component: () => import('../views/Discussion.vue'), meta: { title: '讨论区' },
    },
    {
      path: '/discussion/:id(\\d+)', name: 'discussion-post',
      component: () => import('../views/DiscussionPost.vue'), meta: { title: '讨论区' },
    },
    { path: '/team', name: 'team', component: () => import('../views/Team.vue'), meta: { title: '项目团队' } },
    {
      path: '/favorites', name: 'favorites',
      component: () => import('../views/Favorites.vue'), meta: { requiresLogin: true, title: '我的收藏' },
    },
    {
      path: '/lake', name: 'book-lake',
      component: () => import('../views/BookLake.vue'), meta: { requiresLogin: true, title: '我的书湖' },
    },
    {
      path: '/bottles', name: 'bottles',
      component: () => import('../views/Bottles.vue'), meta: { requiresLogin: true, title: '漂流瓶' },
    },
    {
      path: '/account', name: 'account',
      component: () => import('../views/Profile.vue'), meta: { requiresLogin: true, title: '账号设置' },
    },
    {
      path: '/connections', name: 'connections',
      component: () => import('../views/Connections.vue'), meta: { requiresLogin: true, title: '关注与粉丝' },
    },
    {
      path: '/readers/:id(\\d+)', name: 'reader',
      component: () => import('../views/ReaderProfile.vue'), meta: { requiresLogin: true, title: '读者主页' },
    },
    {
      path: '/readers/:id(\\d+)/connections', name: 'reader-connections',
      component: () => import('../views/Connections.vue'), meta: { requiresLogin: true, title: '关注与粉丝' },
    },
    {
      path: '/feed', name: 'feed',
      component: () => import('../views/Feed.vue'), meta: { requiresLogin: true, title: '关注动态' },
    },
    {
      path: '/messages/:peerId(\\d+)?', name: 'messages',
      component: () => import('../views/Messages.vue'), meta: { requiresLogin: true, title: '站内私信' },
    },
    {
      path: '/admin/books', name: 'admin-books',
      component: () => import('../views/AdminBooks.vue'), meta: { requiresLogin: true, title: '图书管理', admin: true },
    },
    {
      path: '/admin/reviews', name: 'admin-reviews',
      component: () => import('../views/AdminModeration.vue'), meta: { requiresLogin: true, admin: true, title: '书评管理' },
    },
    {
      path: '/admin/users', name: 'admin-users',
      component: () => import('../views/AdminModeration.vue'), meta: { requiresLogin: true, admin: true, title: '用户管理' },
    },
    {
      path: '/admin/bottles', name: 'admin-bottles',
      component: () => import('../views/AdminBottles.vue'), meta: { requiresLogin: true, admin: true, title: '漂流瓶管理' },
    },
    {
      path: '/admin/dashboard', name: 'admin-dashboard',
      component: () => import('../views/AdminDashboard.vue'), meta: { requiresLogin: true, title: '数据看板', admin: true },
    },
    {
      path: '/books/:id(\\d+)', name: 'book',
      component: () => import('../views/BookDetail.vue'), meta: { title: '图书详情' },
    },
    { path: '/login', name: 'login', component: () => import('../views/AccountForm.vue'), meta: { title: '登录', utility: true } },
    {
      path: '/password-reset', name: 'password-reset',
      component: () => import('../views/PasswordReset.vue'), meta: { title: '找回密码', utility: true },
    },
    { path: '/register', name: 'register', component: () => import('../views/AccountForm.vue'), meta: { title: '注册', utility: true } },
    {
      path: '/public-book-lists',
      name: 'public-book-lists',
      component: () => import('../views/BookLists.vue'),
      meta: { title: '公开书单', scrollGroup: 'book-lists' },
    },
    {
      path: '/public-book-lists/:id(\\d+)',
      name: 'public-book-list',
      component: () => import('../views/BookListDetail.vue'), meta: { title: '公开书单详情' },
    },
    {
      path: '/book-lists',
      name: 'book-lists',
      component: () => import('../views/BookLists.vue'),
      meta: { title: '图书书单', requiresLogin: true, scrollGroup: 'book-lists' },
    },
    {
      path: '/book-lists/:id(\\d+)',
      name: 'book-list',
      component: () => import('../views/BookListDetail.vue'),
      meta: { requiresLogin: true, title: '书单详情' },
    },
    {
      path: '/session-unavailable', name: 'session-unavailable', component: () => import('../views/RouteStatus.vue'),
      meta: { title: '暂时无法验证登录状态', utility: true },
    },
    {
      path: '/forbidden', name: 'forbidden', component: () => import('../views/RouteStatus.vue'),
      meta: { title: '需要管理员权限', utility: true },
    },
    {
      path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('../views/RouteStatus.vue'),
      meta: { title: '找不到这个页面', utility: true },
    },
  ],
  scrollBehavior(to, from, savedPosition) {
    if (savedPosition) return savedPosition
    if (to.path === from.path || (to.meta.scrollGroup && to.meta.scrollGroup === from.meta.scrollGroup)) return false
    return { top: 0 }
  },
})

router.afterEach((to, _from, failure) => {
  if (!failure) document.title = `${to.meta.title} · TiHu 鹈鹕`
})

router.beforeEach(async to => {
  if (!to.meta.requiresLogin) return
  const session = useSession(pinia)
  try {
    await session.restore()
  } catch {
    return { name: 'session-unavailable', query: { next: to.fullPath } }
  }
  if (!session.user) return { name: 'login', query: { next: to.fullPath } }
  if (to.meta.admin && session.user.role !== 'ADMIN') return { name: 'forbidden' }
})

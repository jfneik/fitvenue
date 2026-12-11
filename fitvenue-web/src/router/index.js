import { createRouter, createWebHistory } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '../stores/user'

// 路由级懒加载：每个页面按需加载独立 chunk，削减首屏体积（Vite 自动代码分割）
const Login = () => import('../views/Login.vue')
const Home = () => import('../views/Home.vue')
const VenueDetail = () => import('../views/VenueDetail.vue')
const MyOrders = () => import('../views/MyOrders.vue')
const Groups = () => import('../views/Groups.vue')
const Profile = () => import('../views/Profile.vue')
const Admin = () => import('../views/Admin.vue')

const routes = [
  { path: '/login', name: 'login', component: Login, meta: { title: '登录 / 注册' } },
  { path: '/', name: 'home', component: Home, meta: { title: '首页' } },
  { path: '/venue/:id', name: 'venue-detail', component: VenueDetail, meta: { title: '场馆详情' } },
  { path: '/my-orders', name: 'my-orders', component: MyOrders, meta: { title: '我的订单', requiresAuth: true } },
  { path: '/groups', name: 'groups', component: Groups, meta: { title: '拼场大厅' } },
  { path: '/profile', name: 'profile', component: Profile, meta: { title: '个人中心', requiresAuth: true } },
  { path: '/admin', name: 'admin', component: Admin, meta: { title: '管理后台', requiresAuth: true, requiresAdmin: true } },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

// 全局守卫：未登录访问受限页跳 /login；/admin 需 ADMIN 角色
router.beforeEach((to) => {
  const user = useUserStore()
  if (to.meta.requiresAuth && !user.isLogin) {
    ElMessage.warning('请先登录')
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.requiresAdmin && !user.isAdmin) {
    ElMessage.error('该页面仅管理员可访问')
    return user.isLogin ? { path: '/' } : { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.path === '/login' && user.isLogin) {
    return { path: '/' }
  }
  return true
})

// 路由切换后同步浏览器标签页标题（取 meta.title，缺省用品牌名）
router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} - FitVenue 悦动场馆` : 'FitVenue 悦动场馆'
})

export default router
import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import MainLayout from '@/layouts/MainLayout.vue'
import { getToken, getUser } from '@/auth'
import { useUserStore } from '@/store/user'

// A6：静态路由 path 全路径化（对齐 V2~V13 菜单 path 真值）；meta.roles 页面级控制保留（守卫读 roles[]）
const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue'),
    meta: { title: '登录', requiresAuth: false }
  },
  {
    path: '/',
    component: MainLayout,
    redirect: '/report/dashboard',
    children: [
      { path: 'report/dashboard', name: 'Dashboard', component: () => import('@/views/dashboard/index.vue'), meta: { title: '驾驶舱', requiresAuth: true } },
      { path: 'workbench', name: 'Workbench', component: () => import('@/views/workbench/index.vue'), meta: { title: '工作台', requiresAuth: true } },
      { path: 'ops/alarm', name: 'Alarm', component: () => import('@/views/alarm/index.vue'), meta: { title: '报警中心', requiresAuth: true } },
      { path: 'metering/price-tier', name: 'Price', component: () => import('@/views/price/index.vue'), meta: { title: '水价管理', requiresAuth: true } },
      { path: 'system/user', name: 'User', component: () => import('@/views/user/index.vue'), meta: { title: '用户管理', requiresAuth: true, roles: ['admin'] } },
      // T4：系统管理四子页（V2__seed 3200~3500 四菜单项路由落地，侧栏可点→catchAll 兜底解除；
      // meta.roles:['admin'] 对齐 system/user 行款——种子四菜单仅授 admin 角色）
      { path: 'system/role', name: 'Role', component: () => import('@/views/system/role/index.vue'), meta: { title: '角色管理', requiresAuth: true, roles: ['admin'] } },
      { path: 'system/menu', name: 'Menu', component: () => import('@/views/system/menu/index.vue'), meta: { title: '菜单管理', requiresAuth: true, roles: ['admin'] } },
      { path: 'system/dept', name: 'Dept', component: () => import('@/views/system/dept/index.vue'), meta: { title: '部门管理', requiresAuth: true, roles: ['admin'] } },
      { path: 'system/dict', name: 'Dict', component: () => import('@/views/system/dict/index.vue'), meta: { title: '字典管理', requiresAuth: true, roles: ['admin'] } },
      { path: 'asset/customer', name: 'Customer', component: () => import('@/views/customer/index.vue'), meta: { title: '客户档案', requiresAuth: true } },
      { path: 'metering/meter', name: 'Meter', component: () => import('@/views/meter/index.vue'), meta: { title: '抄表管理', requiresAuth: true } },
      { path: 'asset/meter', name: 'MeterInfo', component: () => import('@/views/meterinfo/index.vue'), meta: { title: '表务管理', requiresAuth: true } },
      { path: 'asset/meter/changes', name: 'MeterChanges', component: () => import('@/views/meterinfo/changes.vue'), meta: { title: '表务台账', requiresAuth: true } },
      // T5（B2-2）：独立「表务台账」页落地，P3 死路由收口——上款 T5 决议（B-e）复用 meterinfo 组件的
      // Phase ③ 债务本任务偿还：组件改指 changes.vue（实码 MeterInfoController.changes=
      // GET /api/asset/meter/changes，params customerNo/meterNo 精确 eq+LIMIT 20），复用期备案随拆除。
      { path: 'ops/workorder', name: 'WorkOrder', component: () => import('@/views/workorder/index.vue'), meta: { title: '工单管理', requiresAuth: true } },
      { path: 'ops/inspection', name: 'Inspection', component: () => import('@/views/inspection/index.vue'), meta: { title: '巡检管理', requiresAuth: true } },
      { path: 'ops/notice', name: 'Notice', component: () => import('@/views/notice/index.vue'), meta: { title: '通知公告', requiresAuth: true } },
      // T5（B2-7 lead 扩展）：通知公告落地（V13 5040「通知公告」path /ops/notice）——按钮级权限码
      // ops:notice:save/delete 挂页内写端按钮（v-perms），读端 ops:notice:latest 为菜单 5041 权限。
      { path: 'billing/bill', name: 'Billing', component: () => import('@/views/billing/index.vue'), meta: { title: '账单管理', requiresAuth: true } },
      { path: 'billing/urge', name: 'Urge', component: () => import('@/views/urge/index.vue'), meta: { title: '欠费催缴', requiresAuth: true } },
      { path: 'payment/pay', name: 'Payment', component: () => import('@/views/payment/index.vue'), meta: { title: '支付管理', requiresAuth: true } },
      { path: 'payment/iccard', name: 'IcCard', component: () => import('@/views/iccard/index.vue'), meta: { title: 'IC卡管理', requiresAuth: true } },
      { path: 'payment/reconcile', name: 'Reconcile', component: () => import('@/views/reconcile/index.vue'), meta: { title: '对账管理', requiresAuth: true } },
      { path: 'system/log', name: 'Log', component: () => import('@/views/log/index.vue'), meta: { title: '操作日志', requiresAuth: true } },
      // T2 备案：系统监控页无 OpenWater 后端对应，砍除（Phase ③ 债务可按 /api/system/log+dict 重造）——
      // 原页唯一数据源 GET /system/system/health 在 openwater-server 全源码零对应（微服务健康检查域，
      // OpenWater 单体架构无此域）；meta.roles: ['admin'] 守卫样例随页移除（/system/user 行保留同款守卫）。
      { path: 'report/report', name: 'Report', component: () => import('@/views/report/index.vue'), meta: { title: '统计报表', requiresAuth: true } },
      { path: 'profile', name: 'Profile', component: () => import('@/views/profile/index.vue'), meta: { title: '个人信息', requiresAuth: true } }
    ]
  },
  // T1-R：quality 评审整改——兜底 catchAll：未建页面菜单项点击回落驾驶舱。T5 后 V2~V13 菜单种子
  // 全部落地（T4 四管理页+本任务表务台账/通知公告），兜底仅余无种子项的静态页与未知路径（既有备案）。
  { path: '/:pathMatch(.*)*', redirect: '/report/dashboard' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach(async (to, from, next) => {
  const token = getToken()
  if (to.meta.requiresAuth !== false && !token) {
    next('/login')
  } else if (to.path === '/login' && token) {
    next('/report/dashboard')
  } else {
    // T3 备案：perms 为内存态（store/user.ts 不落 localStorage），刷新后恒空——T3 四页写端按钮挂
    // v-perms（R-W4），指令仅 mounted 判定且视图先于 MainLayout onMounted 挂载 → 首屏有权限按钮
    // 会被误删（admin 亦然）。故登录态存在且 perms 空时在守卫内先重拉（profile+perms 各 1 次 GET），
    // 保证指令求值前集合就绪；pinia 先于 router 装配（main.ts），store 在守卫内可用。
    if (token && useUserStore().perms.size === 0) {
      await useUserStore().fetchUserInfo()
    }
    // 页面级角色控制：meta.roles 声明的路由仅指定角色可入（roles 来自 profile）
    const roles = (to.meta.roles as string[] | undefined) || []
    if (roles.length > 0) {
      // 备案（A6）：plan 块直读 localStorage.getItem('user') 与 auth.ts 存储键 'water_user' 不符
      //（键恒空→admin 恒被弹回 dashboard），最小修正为复用 auth.getUser()（USER_KEY 同源）。
      const user = getUser() || {}
      const mine: string[] = user.roles || []
      if (!roles.some((r: string) => mine.includes(r))) {
        next('/report/dashboard')
        return
      }
    }
    next()
  }
})

router.afterEach((to) => {
  const title = to.meta.title as string | undefined
  document.title = title ? `${title} - OpenWater · 智慧水务开源平台` : 'OpenWater · 智慧水务开源平台'
})

export default router

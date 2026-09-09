import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import MainLayout from '@/layouts/MainLayout.vue'
import { getToken, getUser } from '@/auth'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue'),
    meta: { title: '登录', requiresAuth: false }
  },
  {
    path: '/bigscreen',
    name: 'BigScreen',
    component: () => import('@/views/bigscreen/index.vue'),
    meta: { title: '数据大屏', requiresAuth: true }
  },
  {
    path: '/',
    component: MainLayout,
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/index.vue'),
        meta: { title: '首页', requiresAuth: true }
      },
      {
        path: 'workbench',
        name: 'Workbench',
        component: () => import('@/views/workbench/index.vue'),
        meta: { title: '工作台', requiresAuth: true }
      },
      {
        path: 'alarm',
        name: 'Alarm',
        component: () => import('@/views/alarm/index.vue'),
        meta: { title: '报警中心', requiresAuth: true }
      },
      {
        path: 'price',
        name: 'Price',
        component: () => import('@/views/price/index.vue'),
        meta: { title: '水价管理', requiresAuth: true }
      },
      {
        path: 'user',
        name: 'User',
        component: () => import('@/views/user/index.vue'),
        meta: { title: '用户管理', requiresAuth: true, roles: ['admin'] }
      },
      {
        path: 'company',
        name: 'Company',
        component: () => import('@/views/company/index.vue'),
        meta: { title: '供水公司管理' }
      },
      {
        path: 'customer',
        name: 'Customer',
        component: () => import('@/views/customer/index.vue'),
        meta: { title: '客户档案' }
      },
      {
        path: 'data-access',
        name: 'DataAccess',
        component: () => import('@/views/dataAccess/index.vue'),
        meta: { title: '数据接入' }
      },
      {
        path: 'meter',
        name: 'Meter',
        component: () => import('@/views/meter/index.vue'),
        meta: { title: '抄表管理' }
      },
      {
        path: 'meterinfo',
        name: 'MeterInfo',
        component: () => import('@/views/meterinfo/index.vue'),
        meta: { title: '表务管理' }
      },
      {
        path: 'workorder',
        name: 'WorkOrder',
        component: () => import('@/views/workorder/index.vue'),
        meta: { title: '工单管理' }
      },
      {
        path: 'inspection',
        name: 'Inspection',
        component: () => import('@/views/inspection/index.vue'),
        meta: { title: '巡检管理' }
      },
      {
        path: 'billing',
        name: 'Billing',
        component: () => import('@/views/billing/index.vue'),
        meta: { title: '账单管理' }
      },
      {
        path: 'urge',
        name: 'Urge',
        component: () => import('@/views/urge/index.vue'),
        meta: { title: '欠费催缴' }
      },
      {
        path: 'payment',
        name: 'Payment',
        component: () => import('@/views/payment/index.vue'),
        meta: { title: '支付管理' }
      },
      {
        path: 'iccard',
        name: 'IcCard',
        component: () => import('@/views/iccard/index.vue'),
        meta: { title: 'IC卡管理' }
      },
      {
        path: 'reconcile',
        name: 'Reconcile',
        component: () => import('@/views/reconcile/index.vue'),
        meta: { title: '对账管理' }
      },
      {
        path: 'log',
        name: 'Log',
        component: () => import('@/views/log/index.vue'),
        meta: { title: '操作日志', requiresAuth: true }
      },
      {
        path: 'system',
        name: 'System',
        component: () => import('@/views/system/index.vue'),
        meta: { title: '系统监控', requiresAuth: true, roles: ['admin'] }
      },
      {
        path: 'report',
        name: 'Report',
        component: () => import('@/views/report/index.vue'),
        meta: { title: '报表中心', requiresAuth: true }
      },
      {
        path: 'profile',
        name: 'Profile',
        component: () => import('@/views/profile/index.vue'),
        meta: { title: '个人信息', requiresAuth: true }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach((to, from, next) => {
  const token = getToken()
  if (to.meta.requiresAuth !== false && !token) {
    if (to.path === '/login') {
      next()
    } else {
      next('/login')
    }
  } else if (to.path === '/login' && token) {
    next('/dashboard')
  } else {
    // 页面级角色控制：meta.roles 声明的路由仅指定角色可入
    const roles = to.meta.roles as string[] | undefined
    if (roles && roles.length > 0) {
      const roleKey = getUser()?.roleKey || ''
      if (!roles.includes(roleKey)) {
        next('/dashboard')
        return
      }
    }
    next()
  }
})

router.afterEach((to) => {
  const title = to.meta.title as string | undefined
  document.title = title ? `${title} - 水务数据资源整合平台` : '水务数据资源整合平台'
})

export default router

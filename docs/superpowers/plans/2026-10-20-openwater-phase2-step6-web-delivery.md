# OpenWater Phase ② Step 6：openwater-web 前端交付 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 将 water-web（Vue3+TS+Element Plus+Vite5）平移收编为 openwater-web 并对接 OpenWater 后端，完成 V14 演示种子+开源交付五件套+tag v0.1.0。

**Architecture:** 方案 A 平移收编：全仓 copy 为基底，改动集中于对接适配层 A1~A10（api URL/登录/store/指令/动态菜单/路由全路径化）；views 预计零改（URL 全在 api 层，grep 实证）。后端零改动。

**Tech Stack:** Vue3.4/TS5.5/Element Plus 2.7/Vite5/Pinia/vue-router4/echarts6/axios+SpringBoot 后端（已交付 249 测）。

---

## 全局纪律（每个 subagent 任务书复述）

1. **禁 `git add -A`/`git add .`**（根级）——旧仓 water-supply-platform/ 与 water-web/ 存量脏改动零触碰；本步新建 `openwater-web/`，**允许目录级定点 add（`git add openwater-web/...`），每次提交前 `git status --short` 复核暂存集合仅含 openwater-web/docs 路径**。
2. **V1~V13 迁移冻结**；本步唯一迁移=V14__demo_showcase.sql（T6 落盘，Flyway apply 归 T7 Gate）。后端 Java **零改动**（R-W1）——回归锚 `mvn clean verify` 249 全绿（T7 Gate 复跑）。
3. **plan 内联块=唯一实现口径**；散文与块冲突以块为准（六度先例）；「复制源+差异表」方法先例（Step5 WorkOrderController orchestrator 裁定案）。执行中对磁盘真值与块的冲突：最小修正+javadoc/行内备案注释+报告申报。
4. **前端编译门=`npm run build`（=vue-tsc --noEmit && vite build）零错**；TS 报错最小修正+备案（不重构不改型）。node/npm 本机可用；openwater-web 无 node_modules 需先 `npm install`（T1 一次）。
5. **spec §9 陷阱预防授权**：TS 类型/EasyExcel/axios mock 陷阱现场选用+预防注释（先例 a714508/c2ba426/61a77ff/aed89dd/446d8ce）。
6. commit 文案=块原文逐字；测试/验证命令 workdir 标注；pwsh 引号口径。
7. 报告格式 A~E+末行 `RESPONSE: PASS/FAIL/DONE`；禁区逐项确认；零凭据输出。
8. **中文文案保真**（R-W7）：站点标题改「OpenWater · 智慧水务开源平台」；页面内业务中文照旧。

---

### Task 1: openwater-web 平移+对接适配层（A1~A10）

**Files:**
- Create（copy）: `openwater-web/**` ← water-web（排除 node_modules/dist/.git）
- Modify（copy 后适配）: `openwater-web/src/api/request.ts`、`src/api/login.ts`、`src/store/user.ts`、`src/directives/permission.ts`、`src/layouts/MainLayout.vue`、`src/router/index.ts`、`package.json`、`src/main.ts`

- [x] **Step 1: 全仓 copy 基底（含砍除）**

```powershell
robocopy D:\shuiwu\water-web D:\shuiwu\openwater-web /E /XD node_modules dist .git /XF package-lock.json
# 复制后按砍除清单删除（views 3 目录 + api 5 文件 + operators.ts）：
Remove-Item -Recurse -Force D:\shuiwu\openwater-web\src\views\bigscreen,
  D:\shuiwu\openwater-web\src\views\company,
  D:\shuiwu\openwater-web\src\views\dataAccess
Remove-Item -Force D:\shuiwu\openwater-web\src\api\company.ts,
  D:\shuiwu\openwater-web\src\api\dataAccess.ts,
  D:\shuiwu\openwater-web\src\api\fieldMapping.ts,
  D:\shuiwu\openwater-web\src\api\lineage.ts,
  D:\shuiwu\openwater-web\src\api\operators.ts
```

Expected: openwater-web 就位；views 20 目录；api 18 文件（含 notice.ts）。

- [x] **Step 2: A1 request.ts（全文替换）**

```ts
import axios, { type AxiosInstance, type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import { getToken, removeToken } from '@/auth'
import router from '@/router'

export interface ApiResult<T = any> {
  code: number
  message: string
  data: T
  timestamp: number
}

const service: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '/api',
  timeout: 30000
})

service.interceptors.request.use(
  (config) => {
    const token = getToken()
    if (token) {
      config.headers['Authorization'] = `Bearer ${token}`
    }
    // OpenWater 适配（A1）：操作人由后端 OperLogAspect 从 SecurityContext 提取，
    // 旧网关透传头 X-User-Id/X-User-Name 不再注入（死码砍除）。
    return config
  },
  (error) => Promise.reject(error)
)

service.interceptors.response.use(
  (response) => {
    const res = response.data as ApiResult
    if (res.code === 401) {
      removeToken()
      router.push('/login')
      return Promise.reject(new Error('登录已过期，请重新登录'))
    }
    if (res.code !== 200) {
      ElMessage.error(res.message || '请求失败')
      return Promise.reject(new Error(res.message || '请求失败'))
    }
    return res as any
  },
  (error) => {
    // HTTP 状态 401（协议级，D-S0-1 分型）与业务体 code=401 同等处理
    if (error.response?.status === 401) {
      removeToken()
      ElMessage.error('登录已过期，请重新登录')
      router.push('/login')
      return Promise.reject(error)
    }
    const msg = error.response?.data?.message || error.response?.data?.msg || error.message || '网络异常'
    ElMessage.error(msg)
    return Promise.reject(error)
  }
)

export function request<T = any>(config: AxiosRequestConfig): Promise<ApiResult<T>> {
  return service.request(config) as Promise<ApiResult<T>>
}

export default service
```

- [x] **Step 3: A2 login.ts（全文替换）**

```ts
import request from '@/api/request'

export interface LoginCredentials {
  username: string
  password: string
}

// OpenWater 适配（A2）：POST /api/system/auth/login → Result{data:{accessToken,...}}
export interface LoginPayload {
  accessToken: string
  userId?: number
  username?: string
}

export function login(credentials: LoginCredentials) {
  return request<LoginPayload>({
    url: '/system/auth/login',
    method: 'post',
    data: credentials
  })
}

export function getCurrentUser() {
  return request({
    url: '/system/auth/profile',
    method: 'get'
  })
}

export function logout() {
  return request({
    url: '/system/auth/logout',
    method: 'post'
  })
}

export function fetchPerms() {
  return request<string[]>({
    url: '/system/auth/perms',
    method: 'get'
  })
}
```

- [x] **Step 4: A3 store/user.ts（全文替换）**

```ts
import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { getToken, setToken, removeToken, getUser, setUser } from '@/auth'
import { login as apiLogin, getCurrentUser, logout as apiLogout, fetchPerms } from '@/api/login'

// OpenWater 适配（A3）：profile 返回 {userId, username, roles[]}；权限码集合来自 /perms
export const useUserStore = defineStore('user', () => {
  const token = ref<string>(getToken() || '')
  const userInfo = ref<any>(getUser() || {})
  const perms = ref<Set<string>>(new Set())
  const roles = computed<string[]>(() => userInfo.value?.roles || [])
  const username = computed<string>(() => userInfo.value?.username || '')

  async function login(credentials: { username: string; password: string }) {
    const res = await apiLogin(credentials)
    if (res.code === 200 && res.data?.accessToken) {
      setToken(res.data.accessToken)
      token.value = res.data.accessToken
      await fetchUserInfo()
      return res
    }
    throw new Error(res.message || '登录失败')
  }

  async function fetchUserInfo() {
    try {
      const res = await getCurrentUser()
      if (res.code === 200 && res.data) {
        userInfo.value = res.data
        setUser(res.data)
      }
      const p = await fetchPerms()
      if (p.code === 200 && p.data) {
        perms.value = new Set(p.data)
      }
    } catch (e) {
      console.error('获取用户信息失败', e)
    }
  }

  function logout() {
    return apiLogout().finally(() => {
      token.value = ''
      userInfo.value = {}
      perms.value = new Set()
      removeToken()
    })
  }

  function hasRole(role: string | string[]): boolean {
    if (!role) return true
    const need = Array.isArray(role) ? role : [role]
    return need.some((r) => roles.value.includes(r))
  }

  function hasPerms(code: string | string[]): boolean {
    if (!code) return true
    const need = Array.isArray(code) ? code : [code]
    return need.some((c) => perms.value.has(c))
  }

  return { token, userInfo, perms, roles, username, login, logout, fetchUserInfo, hasRole, hasPerms }
})
```

- [x] **Step 5: A4 directives/permission.ts（全文替换）**

```ts
import type { App, Directive } from 'vue'
import { useUserStore } from '@/store/user'

// v-permission：页面/元素级角色控制（保留旧语义）
const permission: Directive = {
  mounted(el: HTMLElement, binding) {
    const userStore = useUserStore()
    const { value } = binding
    if (!value) return
    const need = Array.isArray(value) ? value : [value]
    if (!userStore.hasRole(need)) {
      el.parentNode?.removeChild(el)
    }
  }
}

// v-perms（A4 新增）：按钮级权限码控制（读 store.hasPerms，集合来自 GET /system/auth/perms）
const perms: Directive = {
  mounted(el: HTMLElement, binding) {
    const userStore = useUserStore()
    const { value } = binding
    if (!value) return
    const need = Array.isArray(value) ? value : [value]
    if (!userStore.hasPerms(need)) {
      el.parentNode?.removeChild(el)
    }
  }
}

export function setupPermissionDirective(app: App) {
  app.directive('permission', permission)
}

export function setupPermsDirective(app: App) {
  app.directive('perms', perms)
}

export default permission
```

- [x] **Step 6: A5 MainLayout.vue 侧栏动态菜单（差异表编辑）**

读 copy 后的 `openwater-web/src/layouts/MainLayout.vue`，把**静态菜单数组/列表段**替换为动态渲染（保留顶栏/用户区/退出逻辑不动）：

```ts
// <script setup> 增加：
import { ref, onMounted } from 'vue'
import { useUserStore } from '@/store/user'
import request from '@/api/request'
import router from '@/router'

interface MenuNode { id: number; parentId: number; name: string; path: string; icon: string | null; menuType: number; children?: MenuNode[] }
const menus = ref<MenuNode[]>([])

onMounted(async () => {
  // A5：动态菜单=GET /api/system/auth/routes（permsLoader.routeTreeOf），BUTTON(menuType=3) 已在后端过滤
  const res = await request<MenuNode[]>({ url: '/system/auth/routes', method: 'get' })
  if (res.code === 200 && res.data) menus.value = res.data
})

function go(path: string) {
  router.push(path)
}
```

```html
<!-- <template> 侧栏段替换为： -->
<el-menu :default-active="$route.path" router background-color="#001529" text-color="#cfd8e3" active-text-color="#fff">
  <template v-for="m in menus" :key="m.id">
    <el-sub-menu v-if="m.children && m.children.length" :index="m.path">
      <template #title><el-icon v-if="m.icon"><component :is="m.icon"/></el-icon><span>{{ m.name }}</span></template>
      <el-menu-item v-for="c in m.children" :key="c.id" :index="c.path">{{ c.name }}</el-menu-item>
    </el-sub-menu>
    <el-menu-item v-else :index="m.path">
      <el-icon v-if="m.icon"><component :is="m.icon"/></el-icon><span>{{ m.name }}</span>
    </el-menu-item>
  </template>
</el-menu>
```

Expected: 侧栏渲染 V2~V13 全部 DIR/MENU 节点；菜单 path 即路由 full path（与 A6 一致）。

- [x] **Step 7: A6 router/index.ts（全文替换）**

```ts
import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import MainLayout from '@/layouts/MainLayout.vue'
import { getToken } from '@/auth'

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
      { path: 'asset/customer', name: 'Customer', component: () => import('@/views/customer/index.vue'), meta: { title: '客户档案', requiresAuth: true } },
      { path: 'metering/meter', name: 'Meter', component: () => import('@/views/meter/index.vue'), meta: { title: '抄表管理', requiresAuth: true } },
      { path: 'asset/meter', name: 'MeterInfo', component: () => import('@/views/meterinfo/index.vue'), meta: { title: '表务管理', requiresAuth: true } },
      { path: 'ops/workorder', name: 'WorkOrder', component: () => import('@/views/workorder/index.vue'), meta: { title: '工单管理', requiresAuth: true } },
      { path: 'ops/inspection', name: 'Inspection', component: () => import('@/views/inspection/index.vue'), meta: { title: '巡检管理', requiresAuth: true } },
      { path: 'billing/bill', name: 'Billing', component: () => import('@/views/billing/index.vue'), meta: { title: '账单管理', requiresAuth: true } },
      { path: 'billing/urge', name: 'Urge', component: () => import('@/views/urge/index.vue'), meta: { title: '欠费催缴', requiresAuth: true } },
      { path: 'payment/pay', name: 'Payment', component: () => import('@/views/payment/index.vue'), meta: { title: '支付管理', requiresAuth: true } },
      { path: 'payment/iccard', name: 'IcCard', component: () => import('@/views/iccard/index.vue'), meta: { title: 'IC卡管理', requiresAuth: true } },
      { path: 'payment/reconcile', name: 'Reconcile', component: () => import('@/views/reconcile/index.vue'), meta: { title: '对账管理', requiresAuth: true } },
      { path: 'system/log', name: 'Log', component: () => import('@/views/log/index.vue'), meta: { title: '操作日志', requiresAuth: true } },
      { path: 'system', name: 'System', component: () => import('@/views/system/index.vue'), meta: { title: '系统监控', requiresAuth: true, roles: ['admin'] } },
      { path: 'report/report', name: 'Report', component: () => import('@/views/report/index.vue'), meta: { title: '统计报表', requiresAuth: true } },
      { path: 'profile', name: 'Profile', component: () => import('@/views/profile/index.vue'), meta: { title: '个人信息', requiresAuth: true } }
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
    next('/login')
  } else if (to.path === '/login' && token) {
    next('/report/dashboard')
  } else {
    // 页面级角色控制：meta.roles 声明的路由仅指定角色可入（roles 来自 profile）
    const roles = (to.meta.roles as string[] | undefined) || []
    if (roles.length > 0) {
      const user = JSON.parse(localStorage.getItem('user') || '{}')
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
```

- [x] **Step 8: A7/A8/A9 三小件**

- A7：`vite.config.ts` **零改**（proxy '/api'→127.0.0.1:8080 已对 OpenWater 单体；manualChunks/alias 复用）——仅确认不碰。
- A8：`package.json` 改 `"name": "openwater-web"`、`"version": "0.1.0"`（scripts/deps 全保留）。
- A9：`src/main.ts` 增加（其余逐字保留）：

```ts
import { setupPermissionDirective, setupPermsDirective } from '@/directives/permission'
// ... 原有：
setupPermissionDirective(app)
setupPermsDirective(app)
```

- [x] **Step 9: A10 api 层 URL 全扫描对齐（机械步骤+对账表）**

```powershell
Select-String -Path D:\shuiwu\openwater-web\src\api\*.ts -Pattern "url: '([^']+)'" | ForEach-Object { $_.Line.Trim() }
```

对照**路由事实源**（后端 17 controllers 实查）逐文件修正：

| api 文件 | OpenWater 前缀 | 动作 |
|---|---|---|
| alarm.ts | /ops/alarm | page/stats/timeliness/export/scan/handle/{id} |
| workorder.ts | /ops/workorder | page/stats/timeliness/timeliness/trend/export/create/dispatch/{id}/finish/{id} |
| inspection.ts | /ops/inspection | page/create/finish/{id}/report-abnormal/{id}/stats/trend/export |
| notice.ts | /ops/notice | latest/save/delete/{id} |
| report.ts | /report | monthly/monthly/export/dma-balance/workorder-report |
| dashboard.ts | /report/dashboard | stats/recent-bills/recent-payments/trend/bill-status/company-usage/nrw |
| billing.ts | /billing | generate/generate-batch/settle/rollback/page/export |
| urge.ts | /billing/urge | page/export |
| payment.ts | /payment | create/success/refund/page |
| iccard.ts | /payment/iccard | open/recharge/consume/report-loss/page/trans/page/trans/export |
| reconcile.ts | /payment/reconcile | run/page |
| meter.ts | /metering/meter | submit/page/mark-normal/{id}/anomaly-count/export/import/template |
| price.ts | /metering/price-tier | list/save/delete/{id} |
| customer.ts | /asset/customer | page/save/update/status/{id}/{status}/delete/{id}/profile/{id} + apply/{create,page,audit/{id}} |
| meterinfo.ts | /asset/meter | page/save/update/status/{id}/{status}/change/changes/stats |
| user.ts | /system/user | 按 MenuAdminController/UserAdminController 实码对齐（grep 后端确认） |
| login.ts | /system/auth | A3 已改 |
| request.ts | — | 无 url |

**后端路由取证命令**（执行时逐文件跑，禁凭记忆）：

```powershell
Select-String -Path D:\shuiwu\openwater-server\modules\module-*\src\main\java\org\openwater\*\controller\*.java, D:\shuiwu\openwater-server\modules\module-*\src\main\java\org\openwater\*\auth\*.java -Pattern '@(Get|Post|Put|Delete)Mapping\("[^"]*"\)|@RequestMapping\("[^"]*"\)'
```

产出：对账表写入各 api 文件头 javadoc 备案段（文件级，一行一端点）。

- [x] **Step 10: npm install + 编译门**

```powershell
npm --prefix D:\shuiwu\openwater-web install
npm --prefix D:\shuiwu\openwater-web run build
```

Expected: build 零错（vue-tsc 严格检查通过）。TS 报错：最小修正+备案（砍除页面遗留引用/import 类型缺失为高发区）。

- [x] **Step 11: 定点 commit**

```powershell
git add openwater-web/
git status --short | Select-String '^[AM]'   # 复核仅 openwater-web 路径
git commit -m "feat(step6): T1 openwater-web 平移+对接适配层（A1~A10，build 绿）"
```

### Task 2: 系统域页面甄别（user/system/log）

**Files:**
- Verify/Modify: `openwater-web/src/views/user/index.vue`、`src/views/system/index.vue`、`src/views/log/index.vue`、`src/api/user.ts`

- [x] **Step 1: log 页数据源对齐**——`log/index.vue` 改接 `GET /api/system/log/oper-page`（后端 LogQueryController 实查：oper-page/login-page 两端；PageResult<SysOperLog>）。旧页若分页参数不同（page/size→current/size）对齐。
- [x] **Step 2: user 页适配**——`user/index.vue` 消费 api/user.ts（A10 已对齐 /system/user/*）；页面内 `roleKey`/单角色引用改 `roles[]`（v-permission 值不变）；若页面调用字典接口核实 /api/system/dict/*。
- [x] **Step 3: system 监控页甄别**——读 `system/index.vue`：若数据源为 dataAccess 域/kafka/健康检查类无 OpenWater 对应 → 从 views+router 删除并 javadoc 备案；若有 /api/system/dict/menu 对应页 → 保留适配。二选一必须成文。
- [x] **Step 4: build 绿 + 定点 commit**

```powershell
npm --prefix D:\shuiwu\openwater-web run build
git add openwater-web/src/views/user openwater-web/src/views/system openwater-web/src/views/log openwater-web/src/api
git commit -m "feat(step6): T2 系统域页面甄别（log→oper-page/user→roles[]/system 甄别决议）"
```

### Task 3: 资产计量域页面甄别（customer/meter/meterinfo/price）

**Files:**
- Verify/Modify: `openwater-web/src/views/customer/index.vue`、`views/meter/index.vue`、`views/meterinfo/index.vue`、`views/price/index.vue` + 对应 api 文件

- [x] **Step 1: 逐页 API 契约核验**——每页：URL/参数名（current/size/status/companyCode）/body 字段（customerNo/meterNo/lastRead/currentRead/readTime…）对齐 OpenWater 实码（后端 controller 取证 grep 同 A10）；过户申请面（apply create/page/audit）在 customer 页核实权限码 `asset:apply:audit`。
- [x] **Step 2: 修复申报**——参数/字段名不一致处最小修正+行内备案。
- [x] **Step 3: build 绿 + 定点 commit**

```powershell
npm --prefix D:\shuiwu\openwater-web run build
git add openwater-web/src/views/customer openwater-web/src/views/meter openwater-web/src/views/meterinfo openwater-web/src/views/price openwater-web/src/api
git commit -m "feat(step6): T3 资产计量域页面甄别（customer/meter/meterinfo/price 契约对齐）"
```

### Task 4: 计费支付域页面甄别（billing/urge/payment/iccard/reconcile）

**Files:**
- Verify/Modify: `openwater-web/src/views/billing/index.vue`、`views/urge/index.vue`、`views/payment/index.vue`、`views/iccard/index.vue`、`views/reconcile/index.vue` + 对应 api 文件

- [x] **Step 1: 逐页 API 契约核验**——billing（generate/generate-batch/settle?billNo=&paidAmount= @RequestParam 款/rollback?billNo=&refundAmount=/page?status=/export?status=）；urge（page?current=&size=&companyCode=&keyword=/export 同参）；payment（create body/success?paymentNo=&tradeNo=/refund?paymentNo=&amount=/page?payStatus=）；iccard（open body/recharge?cardNo=&amount=/consume 同/report-loss?cardNo=/page/trans/page?cardNo=&current=&size=/trans/export）；reconcile（run body List/page?status=）。**@RequestParam 端点前端须用 params 而非 data**（billing settle/rollback/payment success/refund/iccard recharge 等全数核验）。
- [x] **Step 2: 修复申报**——参数传递形态（params vs data）/字段名/状态字典（pay_status 0创建1支付中2成功3失败4退款；bill status 0未缴1已缴2逾期3作废）不一致处最小修正+行内备案。
- [x] **Step 3: build 绿 + 定点 commit**

```powershell
npm --prefix D:\shuiwu\openwater-web run build
git add openwater-web/src/views/billing openwater-web/src/views/urge openwater-web/src/views/payment openwater-web/src/views/iccard openwater-web/src/views/reconcile openwater-web/src/api
git commit -m "feat(step6): T4 计费支付域页面甄别（billing/urge/payment/iccard/reconcile 契约对齐）"
```

### Task 5: 运营报表域页面甄别（alarm/workorder/inspection/report/dashboard/workbench/profile）

**Files:**
- Verify/Modify: `openwater-web/src/views/alarm/index.vue`、`views/workorder/index.vue`、`views/inspection/index.vue`、`views/report/index.vue`、`views/dashboard/index.vue`、`views/workbench/index.vue`、`views/profile/index.vue`

- [x] **Step 1: 逐页 API 契约核验**——alarm（page?alarmType=&level=&status=/stats/timeliness/export/scan POST/handle/{id}?remark=）；workorder（含 timeliness/trend?days=）；inspection（report-abnormal?abnormalDesc=?核实后端 @RequestParam 名）；report（monthly?year=/dma-balance?year=&month=/workorder-report?year=）；dashboard（七端全 GET 无参/params）；workbench（notice.ts→/ops/notice/latest?limit= 实证已留；若引用 operators.ts 已删则改直调或砍引用）；profile（profile 端数据 userId/username/roles[] 展示对齐）。
- [x] **Step 2: 修复申报**——不一致处最小修正+行内备案（workbench 若有大屏图表接 dashboard 端点对齐）。
- [x] **Step 3: build 绿 + 定点 commit**

```powershell
npm --prefix D:\shuiwu\openwater-web run build
git add openwater-web/src/views/alarm openwater-web/src/views/workorder openwater-web/src/views/inspection openwater-web/src/views/report openwater-web/src/views/dashboard openwater-web/src/views/workbench openwater-web/src/views/profile openwater-web/src/api
git commit -m "feat(step6): T5 运营报表域页面甄别（alarm/workorder/inspection/report/dashboard/workbench/profile 契约对齐）"
```

### Task 6: V14 演示种子 + 交付五件套

**Files:**
- Create: `openwater-server/server/src/main/resources/db/migration/V14__demo_showcase.sql`、`README.md`（仓库根）、`LICENSE`、`docs/deploy.md`、`docs/dev.md`、`.github/workflows/ci.yml`
- Modify: `.gitignore`（若缺项追加）

**方法备案**：列名真值以盘上 V4/V6/V8/V10/V12 DDL 为准（勿凭记忆拼写列名）。**Step 1 前先跑取证**：

- [x] **Step 1: V14 列名取证 + 按数据矩阵落盘 SQL**

```powershell
Select-String -Path D:\shuiwu\openwater-server\server\src\main\resources\db\migration\V4__asset.sql,V6__metering.sql,V8__billing.sql,V10__payment.sql,V12__ops.sql -Pattern '^\s*`(\w+)`'
```

按下列**数据矩阵**逐表写 INSERT（显式列清单照取证结果；id=800 段雪花风格显式值；uk 全防重；时间值照矩阵）：

| 表 | 行数 | 矩阵要点 |
|---|---|---|
| t_customer | 6 | CUST-DM-001~006：张伟/王芳/李娜/赵强/刘敏/陈杰；公司 HQ001×4、SEC001×2；customer_type 1居民×4/2企业×2；status 全 1；地址杭州各街道 |
| t_meter_info | 10 | DM-M-0001~0010：0001~0006→客户 001~006；0007→客户001 二表、0008→客户002 二表、0009→客户003 二表、0010→客户005 二表；caliber DN20（企业 DN25）；install_date 2026-01~06；status 全 0 在用；model LXSG 系/manufacturer 宁波水表 |
| t_meter_read_record | 50 | 10 表×4 个整月（2026-06/07/08/09，read_time=当月 1 日 09:00，uk 满足）递增读数；read_type 8 auto+2 manual；**另加 10 条近期日读**（DM-M-0001/0002 各 5 天：2026-10-15~10-19 09:00，uk 满足）供驾驶舱 7 日趋势；全部 status=1 已出账（对应账单已生成）；usage=current-last（阶梯演示：DM-M-0004 企业 200~340 吨/月，居民 30~140 吨/月） |
| t_bill | 18 | 6 客户×3 月（2026-07/08/09 账期，bill_month=DATE 首日；generate_time=次月 1 日 00:00）：7 月账单 status=1 paid=total；8 月账单 status=1（客户 001~004）/status=2 逾期（客户 005/006，generate 2026-09-01 已>30 天）；9 月账单 status=0 未缴（generate 2026-10-01）；water_fee=该客户当月两表 usage 合×阶梯（0-180=2.8/180-260=3.8/260+=5.6）人工算好逐值写死；sewage/extra=0；uk_bill_natural/customer+month 防重 |
| t_payment_order | 12 | 对应 12 张已缴账单各 1 笔：PAY-DM-20260801001 式单号；pay_channel wechat×5/alipay×3/counter×3/bank×1；pay_status=2；trade_no TRADE-DM-xxx 唯一；pay_time=出账次日 10:00 |
| t_ic_card | 6 | CARD-DM-001~006→客户 001~006：余额 86.50/12.00/45.00/230.00/8.00/120.00（两低余额供报警演示）；total_recharge 对应；CARD-DM-005 status=1 挂失演示；last_recharge_time=2026-09-28 |
| t_ic_card_trans | 12 | 每卡 2 笔（recharge 后 consume）：balance_before/after 算术闭合（如 001：0→200→143.25）；operator_name=admin 或 柜台；remark IC卡充值/IC卡扣费 |
| t_reconcile_record | 6 | 批次 BATCH-DM-20261001000001：6 行对应 6 张 7 月账单（bill_no/payment_no/customer_no/company_code/bill_amount/paid_amount）；4 行 diff=0 status=1 一致；2 行 diff≠0 status=2 不一致（paid_amount 与 bill 差 5/−3）；reconcile_time=2026-10-01 03:00 |
| t_alarm | 8 | 2×BILL_OVERDUE（bizNo BILL:<8月客户005/006账单号>，level=2 WARN，status 0/1 各一）；2×IC_LOW_BALANCE（IC:CARD-DM-002/005，level=1 INFO，status 0）；1×METER_ANOMALY（MR:<DM-M-0004 某读数id>，level=2，status=1 已处理 handler=张伟）；1×RECONCILE_DIFF（RC:<不一致记录id>，level=3 CRITICAL，status=0）；2×IC_LOW_BALANCE 已处理样本（level=1，status=1，handler/handle_remark/handle_time 齐）；content 报文照 AlarmServiceImpl 四款逐字 |
| t_repair_order | 8 | WO-DM-20261001000001~08：3 张 alarm_id 关联（对应报警行）；order_type 1×5/2×2/3×1；status 0×2/1×2/2×4；dispatcher=admin；handler 张伟/李娜/王强；result 处理完成/已修复/现场复核无异常；dispatch_time/finish_time 递进 |
| t_inspection | 6 | INS-DM-20261001000001~06：type 1管网×3/2表井×2/3大表×1；status 0×2/1×3/2×1（异常行 abnormal_desc+order_no 关联工单+finish_time）；inspector 王强/周洁；plan_date 2026-10-05~10-25；address 杭州各片区 |

行数合计 ≈ 132（+种子公告已在 V13 无需重复）。**uk 自检**：

```powershell
# 落盘后自查：重复键 grep（bill_no/payment_no/trade_no/card_no/(customer_no+bill_month)/(customer_no+meter_no+read_time)/uk_type_biz）
Select-String -Path D:\shuiwu\openwater-server\server\src\main\resources\db\migration\V14__demo_showcase.sql -Pattern "BILL-DM-|PAY-DM-|TRADE-DM-|CARD-DM-" | Group-Object { ($_.Line -split "'")[1] } | Where-Object Count -gt 1
```

Expected: 空输出（零重复）。

- [x] **Step 2: README.md（仓库根，全文）**

````markdown
# OpenWater · 智慧水务开源平台

模块化单体智慧水务平台：客户档案 / 表务台账 / 阶梯水价 / 抄表 / 账单核销 / 支付与退款 / IC 卡 / 对账 / 报警中心 / 工单巡检 / 统计报表 / 驾驶舱。

- 技术栈：Java 17 + Spring Boot 3 + MyBatis-Plus 3.5.7 + Flyway + MySQL 8 + Redis + Vue3 + Element Plus + Vite
- 协议：[MIT](LICENSE)

## 快速开始

### 后端（openwater-server）

```bash
cd openwater-server
# 1. 准备 MySQL 8 与 Redis（可用任意实例；建库 openwater）
# 2. 配置环境变量（或 deploy/.env）：
#    MYSQL_HOST / MYSQL_PORT / MYSQL_USER / MYSQL_PASSWORD / MYSQL_DB / REDIS_HOST / REDIS_PORT
# 3. 启动（Flyway 自动建表 V1~V14）：
mvn -pl server -am package -DskipTests
java -jar server/target/openwater-server-0.1.0-SNAPSHOT.jar
```

默认账号（V2 种子）：`admin / admin123`（管理员）、`operator / 123456`（受限演示账号，用于 403 遮罩演示）。

### 前端（openwater-web）

```bash
cd openwater-web
npm install
npm run dev        # 开发：http://localhost:5173（/api 代理到 127.0.0.1:8080）
npm run build      # 产物 dist/
```

## 模块结构

| 模块 | 职责 |
|---|---|
| framework/starter-* | common/web/security/data/cache/job/mq 基建 |
| module-system | 用户/角色/部门/菜单/字典/操作日志/登录认证 |
| module-asset | 客户档案/水表台账/表务变更/过户申请 |
| module-metering | 阶梯水价/抄表记录（幂等三元组） |
| module-billing | 账单生成/核销/回滚/欠费催缴 |
| module-payment | 支付单/退款/IC 卡/对账 |
| module-ops | 报警中心/维修工单/巡检/通知公告（@ConditionalOnProperty 按需启停） |
| module-report | 月度报表（CJJ92）/DMA 水量平衡/驾驶舱（120s 缓存） |
| openwater-web | Vue3 前端（动态菜单/v-perms 按钮权限） |

## 文档

- 部署指南：[docs/deploy.md](docs/deploy.md)
- 开发指南：[docs/dev.md](docs/dev.md)

## License

[MIT](LICENSE)
````

- [x] **Step 3: LICENSE（MIT 标准全文，版权行 `Copyright (c) 2026 OpenWater Contributors`）+ docs/deploy.md + docs/dev.md**

- `LICENSE`：MIT 标准模板全文（Permission/Notice 两段，中文注释行可免）。
- `docs/deploy.md`：环境要求（JDK17/Node20+/MySQL8/Redis）→ 建库 → 后端配置与启动（环境变量表六键+JWT 密钥说明 WATER_JWT_SECRET 必须≥32 字符）→ Flyway 说明（V1~V14 自动执行，禁止手工改）→ 前端构建与 Nginx 反代示例（location /api → 后端 8080；/ → dist）→ 账号与首次登录 → 按需启停开关说明（OPENWATER_MODULES_OPS_ENABLED / OPENWATER_MODULES_REPORT_ENABLED，默认 true）。
- `docs/dev.md`：仓库结构 → 后端开发（模块规约/三段式纪律摘要/MapperScan/Result 规约/ OperLog·hasPermi 惯例/迁移纪律）→ 前端开发（目录结构/request 封装/动态菜单/v-perms/新增页面步骤）→ 测试（mvn verify/npm run build）→ 提交纪律（禁 add -A/定点 commit）。

- [x] **Step 4: .github/workflows/ci.yml（全文）**

```yaml
name: CI
on:
  push:
    branches: [master]
  pull_request:

jobs:
  backend:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: '17', cache: maven }
      - name: Build & Test (openwater-server)
        working-directory: openwater-server
        run: mvn -B verify
  frontend:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-node@v4
        with: { node-version: '20', cache: npm, cache-dependency-path: openwater-web/package-lock.json }
      - name: Build (openwater-web)
        working-directory: openwater-web
        run: |
          npm install
          npm run build
```

- [x] **Step 5: .gitignore 复核**——读根 `.gitignore`，缺则追加：`openwater-web/node_modules/`、`openwater-web/dist/`、`*.local`。
- [x] **Step 6: 定点 commit**

```powershell
git add openwater-server/server/src/main/resources/db/migration/V14__demo_showcase.sql README.md LICENSE docs/deploy.md docs/dev.md .github/workflows/ci.yml .gitignore
git status --short | Select-String '^[AM]'
git commit -m "feat(step6): T6 V14 演示种子+交付五件套（README/LICENSE/docs/CI/gitignore）"
```

---

### Task 7: Gate（Phase ② 收官验收 + v0.1.0）

**Files:**
- Modify: `docs/superpowers/plans/2026-10-17-openwater-phase1-PROGRESS.md`（追加 Step 6 Gate 段）、本 plan（checkbox 勾选）

- [ ] **Step 1: 后端回归**——`mvn clean verify`（workdir `openwater-server`）→ BUILD SUCCESS **249 全绿**（module-ops 39/report 11/其余对齐 T11 基线）。
- [ ] **Step 2: 前端编译门**——`npm --prefix D:\shuiwu\openwater-web run build` → 零错。
- [ ] **Step 3: 环境+启动**——docker daemon 复活先决+`docker start deploy-mysql-1 deploy-redis-1`（若 Exited）；8080 复检 FREE；`.env` 4 键变量展开（MYSQL_HOST=127.0.0.1 补注入/MYSQL_DB=openwater/REDIS_PORT=16379）+`WATER_JWT_SECRET` 现场 64 hex（零打印零落盘）；真实 JVM 直启 jar（`D:\Program Files\Java\jdk-17\bin\java.exe`）；boot.err 0 字节+FATAL/generated password 扫描 0 命中；**Flyway history 恰 14 行全 success=1（v1~v14，V14 首次 apply）**。
- [ ] **Step 4: 冒烟 14 行（走 5173 vite dev 代理或直连 8080，以实际拓扑定；全程 admin token）**

| # | 冒烟 | 期望 |
|---|---|---|
| 1 | POST /api/system/auth/login admin/admin123 | 200 code=200 data.accessToken；userId=5001 |
| 2 | GET /api/system/auth/routes | 菜单树非空（V2~V13 全 DIR/MENU） |
| 3 | GET /api/system/auth/perms | 含 `billing:bill:settle`/`ops:alarm:page` |
| 4 | GET /api/asset/customer/page | total≥6（V14 客户） |
| 5 | GET /api/metering/meter/page | total≥10；price-tier/list=3 档 |
| 6 | GET /api/billing/page | total≥18；status 0/1/2 混合 |
| 7 | POST /api/billing/settle?billNo=<9月账单>&paidAmount=<total> | 200；账单 status→1 paid→total（核销红线复验） |
| 8 | GET /api/ops/alarm/page | total≥8（V14 报警） |
| 9 | POST /api/ops/workorder/create（带 alarmId）→dispatch→finish | 三态机闭环；源报警 status→1（联动闭环复验） |
| 10 | GET /api/report/dashboard/stats | 六键非零+currentUserId=5001 |
| 11 | GET /api/report/dashboard/trend | 7 日数组含 V14 近期日读非零 |
| 12 | GET /api/report/report/monthly?year=2026 | rows=12+summary（nrw/recovery 合理） |
| 13 | operator 登录→GET /api/ops/alarm/page + POST /api/payment/pay(create) | **403「没有相关权限」×2**；BAD_WRITE=0 |
| 14 | GET /api/ops/notice/latest | ≥2 行（V13 种子） |

- [ ] **Step 5: 启停验证（D-O8）**——杀 java→`OPENWATER_MODULES_REPORT_ENABLED=false` 重启→report/dashboard 端点不可达（404/500 信封）+`/api/ops/alarm/page` 200（ops 存活）→杀→还原默认重启→两域 200。两轮证据留档。
- [ ] **Step 6: 回收**——杀 java（Win32_Process CommandLine 过滤）+5173 dev server 清理（若启用）→`java_left=0`/8080 FREE/5173 FREE。
- [ ] **Step 7: tag v0.1.0**——全部绿后：`git tag -a v0.1.0 -m "OpenWater v0.1.0：模块化单体+开源交付（Phase ② 收官）"`（pom 保持 0.1.0-SNAPSHOT 不改）。
- [ ] **Step 8: 台账落盘**——PROGRESS 追加「Phase ② Step 6 Gate」段（verify/build/启动/Flyway 14 行/冒烟 14 行表/启停两轮/备案清单）；本 plan checkbox 全勾（行首 replaceAll）；定点 add 两 docs 文件→commit `docs(step6): T7 Gate 验收（v0.1.0 交付）`；**Phase ② 全程收官汇报**（七步链/commit 全链/249 测/交付物/债务台账终态）。

---

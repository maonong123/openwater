import { getToken, getUser } from '@/auth'
import { useUserStore } from '@/store/user'

/**
 * 路由守卫逻辑（登录态判定 + 页面级角色控制 + 权限重拉）。
 *
 * 抽离为独立模块：不依赖 vue-router（测试无需 jsdom/stub window），router/index.ts 仅注册。
 *
 * 备案（A6/T3）：页面级角色读 getUser()（USER_KEY 同源）；perms 内存态，登录态存在但
 * perms 空时先重拉，保证 v-perms 指令求值前集合就绪。
 */
export async function beforeEachGuard(
  to: { path: string; meta?: Record<string, any> },
  _from: unknown,
  next: (to?: string) => void,
): Promise<void> {
  const meta = to.meta ?? {}
  const token = getToken()
  if (meta.requiresAuth !== false && !token) {
    next('/login')
    return
  }
  if (to.path === '/login' && token) {
    next('/report/dashboard')
    return
  }
  // T3 备案：perms 为内存态（store/user.ts 不落 localStorage），刷新后恒空——T3 四页写端按钮挂
  // v-perms（R-W4），指令仅 mounted 判定且视图先于 MainLayout onMounted 挂载 → 首屏有权限按钮
  // 会被误删（admin 亦然）。故登录态存在且 perms 空时在守卫内先重拉（profile+perms 各 1 次 GET），
  // 保证指令求值前集合就绪；pinia 先于 router 装配（main.ts），store 在守卫内可用。
  if (token && useUserStore().perms.size === 0) {
    await useUserStore().fetchUserInfo()
  }
  // 页面级角色控制：meta.roles 声明的路由仅指定角色可入（roles 来自 profile）
  const roles = (meta.roles as string[] | undefined) || []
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

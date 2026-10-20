import { useUserStore } from '@/store/user'

/**
 * 检查用户是否具有指定角色
 */
export function hasPermission(roles: string | string[]): boolean {
  const userStore = useUserStore()
  return userStore.hasRole(roles)
}

/**
 * 检查是否已登录
 */
export function isAuthenticated(): boolean {
  const userStore = useUserStore()
  return !!userStore.token
}

/**
 * 获取当前用户信息
 */
export function getCurrentUser() {
  const userStore = useUserStore()
  return userStore.userInfo
}

/**
 * 获取用户角色
 */
export function getUserRole(): string {
  const userStore = useUserStore()
  // A3 适配备案：store 已无 roleKey 单值（profile 返回 roles[]）——取首个角色，语义等价旧单角色读法
  return (userStore.userInfo?.roles || [])[0] || ''
}

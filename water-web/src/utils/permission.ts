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
  return userStore.roleKey
}

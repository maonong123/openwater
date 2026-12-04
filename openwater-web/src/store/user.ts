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
    const need = Array.isArray(role) ? role : (role ? [role] : [])
    if (need.length === 0) return true
    return need.some((r) => roles.value.includes(r))
  }

  function hasPerms(code: string | string[]): boolean {
    const need = Array.isArray(code) ? code : (code ? [code] : [])
    if (need.length === 0) return true
    return need.some((c) => perms.value.has(c))
  }

  return { token, userInfo, perms, roles, username, login, logout, fetchUserInfo, hasRole, hasPerms }
})

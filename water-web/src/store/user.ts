import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { getToken, setToken, removeToken, getUser, setUser } from '@/auth'
import { login as apiLogin, getCurrentUser, logout as apiLogout } from '@/api/login'

export const useUserStore = defineStore('user', () => {
  const token = ref<string>(getToken() || '')
  const userInfo = ref<any>(getUser() || {})
  const roleKey = computed(() => userInfo.value?.roleKey || '')

  async function login(credentials: { username: string; password: string }) {
    const res = await apiLogin(credentials)
    if (res.code === 200 && res.token) {
      setToken(res.token)
      token.value = res.token
      // 拉取用户信息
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
    } catch (e) {
      console.error('获取用户信息失败', e)
    }
  }

  function logout() {
    return apiLogout().finally(() => {
      token.value = ''
      userInfo.value = {}
      removeToken()
    })
  }

  function hasRole(role: string | string[]): boolean {
    if (!role) return true
    const roles = Array.isArray(role) ? role : [role]
    return roles.includes(roleKey.value)
  }

  return { token, userInfo, roleKey, login, logout, fetchUserInfo, hasRole }
})

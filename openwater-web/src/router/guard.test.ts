import { describe, it, expect, vi, beforeEach } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'

// Mock 依赖：守卫读 token/getUser 判定登录态，store 读 perms 判定是否需重拉
vi.mock('@/auth', () => ({
  getToken: vi.fn(() => null),
  getUser: vi.fn(() => null),
  setToken: vi.fn(),
  removeToken: vi.fn(),
  setUser: vi.fn(),
}))

vi.mock('@/api/login', () => ({
  login: vi.fn(),
  getCurrentUser: vi.fn(),
  logout: vi.fn(),
  fetchPerms: vi.fn(),
}))

import { beforeEachGuard } from '@/router/guard'
import { getToken, getUser } from '@/auth'
import { useUserStore } from '@/store/user'

const next = vi.fn()

function runGuard(to: { path: string; meta?: any }) {
  next.mockClear()
  return beforeEachGuard(to, { path: '/' }, next)
}

describe('router 守卫：登录态判定', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
    vi.mocked(getToken).mockReturnValue(null)
    vi.mocked(getUser).mockReturnValue(null)
  })

  it('未登录访问受保护页 → 跳转 /login', async () => {
    await runGuard({ path: '/report/dashboard', meta: { requiresAuth: true } })
    expect(next).toHaveBeenCalledWith('/login')
  })

  it('未登录访问登录页 → 放行', async () => {
    await runGuard({ path: '/login', meta: { requiresAuth: false } })
    expect(next).toHaveBeenCalledWith()
  })

  it('已登录访问登录页 → 跳转 /report/dashboard（不留在登录页）', async () => {
    vi.mocked(getToken).mockReturnValue('token-1')
    await runGuard({ path: '/login', meta: { requiresAuth: false } })
    expect(next).toHaveBeenCalledWith('/report/dashboard')
  })
})

describe('router 守卫：页面级角色控制', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
    vi.mocked(getToken).mockReturnValue('token-1')
    vi.mocked(getUser).mockReturnValue(null)
  })

  it('meta.roles 为空 → 任何登录用户放行', async () => {
    await runGuard({ path: '/report/dashboard', meta: { requiresAuth: true } })
    expect(next).toHaveBeenCalledWith()
  })

  it('meta.roles 命中当前角色 → 放行', async () => {
    vi.mocked(getUser).mockReturnValue({ userId: 7, username: 'admin', roles: ['admin'] })
    await runGuard({ path: '/system/user', meta: { requiresAuth: true, roles: ['admin'] } })
    expect(next).toHaveBeenCalledWith()
  })

  it('meta.roles 未命中当前角色 → 跳转 /report/dashboard', async () => {
    vi.mocked(getUser).mockReturnValue({ userId: 7, username: 'operator', roles: ['operator'] })
    await runGuard({ path: '/system/user', meta: { requiresAuth: true, roles: ['admin'] } })
    expect(next).toHaveBeenCalledWith('/report/dashboard')
  })

  it('无角色用户访问 admin 页 → 跳转 /report/dashboard', async () => {
    vi.mocked(getUser).mockReturnValue({ userId: 7, username: 'nobody', roles: [] })
    await runGuard({ path: '/system/role', meta: { requiresAuth: true, roles: ['admin'] } })
    expect(next).toHaveBeenCalledWith('/report/dashboard')
  })
})

describe('router 守卫：权限重拉', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
    vi.mocked(getToken).mockReturnValue('token-1')
    vi.mocked(getUser).mockReturnValue({ userId: 7, username: 'admin', roles: ['admin'] })
  })

  it('perms 为空时守卫触发 fetchUserInfo 重拉（防首屏按钮被误删）', async () => {
    const store = useUserStore()
    store.perms = new Set()
    const spy = vi.spyOn(store, 'fetchUserInfo').mockResolvedValue(undefined)

    await runGuard({ path: '/report/dashboard', meta: { requiresAuth: true } })

    expect(spy).toHaveBeenCalled()
  })

  it('perms 非空时不重复拉取', async () => {
    const store = useUserStore()
    store.perms = new Set(['system:user:list'])
    const spy = vi.spyOn(store, 'fetchUserInfo').mockResolvedValue(undefined)

    await runGuard({ path: '/report/dashboard', meta: { requiresAuth: true } })

    expect(spy).not.toHaveBeenCalled()
  })
})

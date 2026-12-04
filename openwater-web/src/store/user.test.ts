import { describe, it, expect, vi, beforeEach } from 'vitest'
import { setActivePinia, createPinia } from 'pinia'

// Mock 依赖：避免 localStorage 与 axios 真实调用（无 jsdom 依赖）
vi.mock('@/auth', () => ({
  getToken: vi.fn(() => null),
  setToken: vi.fn(),
  removeToken: vi.fn(),
  getUser: vi.fn(() => null),
  setUser: vi.fn(),
}))

vi.mock('@/api/login', () => ({
  login: vi.fn(),
  getCurrentUser: vi.fn(),
  logout: vi.fn(),
  fetchPerms: vi.fn(),
}))

import { useUserStore } from '@/store/user'
import * as auth from '@/auth'
import * as api from '@/api/login'
import type { ApiResult } from '@/api/request'

// mock 响应工厂：补全 ApiResult 必填字段（timestamp）
const ok = <T>(data: T) => ({ code: 200, message: 'ok', data, timestamp: Date.now() }) as ApiResult<T>

describe('useUserStore 权限判定', () => {
  beforeEach(() => {
    // 组件外使用 store 必须先激活 Pinia 实例
    setActivePinia(createPinia())
    vi.clearAllMocks()
    vi.mocked(auth.getToken).mockReturnValue(null)
    vi.mocked(auth.getUser).mockReturnValue(null)
  })

  it('hasRole 空值默认放行（无角色约束）', () => {
    const store = useUserStore()
    expect(store.hasRole('')).toBe(true)
    expect(store.hasRole([])).toBe(true)
  })

  it('hasRole 单角色命中', () => {
    vi.mocked(auth.getUser).mockReturnValue({ userId: 7, username: 'admin', roles: ['admin'] })
    const store = useUserStore()
    expect(store.hasRole('admin')).toBe(true)
    expect(store.hasRole('operator')).toBe(false)
  })

  it('hasRole 数组参数任一命中即放行', () => {
    vi.mocked(auth.getUser).mockReturnValue({ userId: 7, username: 'admin', roles: ['admin'] })
    const store = useUserStore()
    expect(store.hasRole(['operator', 'admin'])).toBe(true)
    expect(store.hasRole(['operator', 'viewer'])).toBe(false)
  })

  it('hasPerms 空值默认放行（无权限约束）', () => {
    const store = useUserStore()
    expect(store.hasPerms('')).toBe(true)
    expect(store.hasPerms([])).toBe(true)
  })

  it('hasPerms 单权限码命中', () => {
    vi.mocked(auth.getUser).mockReturnValue({ userId: 7, username: 'admin', roles: ['admin'] })
    const store = useUserStore()
    // 手动填充 perms（fetchUserInfo 由 API 返回，此处直接测 hasPerms 判定逻辑）
    store.perms = new Set(['system:user:list', 'system:user:create'])
    expect(store.hasPerms('system:user:list')).toBe(true)
    expect(store.hasPerms('system:user:delete')).toBe(false)
  })

  it('hasPerms 数组参数任一命中即放行', () => {
    vi.mocked(auth.getUser).mockReturnValue({ userId: 7, username: 'admin', roles: ['admin'] })
    const store = useUserStore()
    store.perms = new Set(['system:user:list'])
    expect(store.hasPerms(['system:user:delete', 'system:user:list'])).toBe(true)
    expect(store.hasPerms(['system:user:delete', 'system:role:list'])).toBe(false)
  })

  it('roles 与 username 从 userInfo 计算得出', () => {
    vi.mocked(auth.getUser).mockReturnValue({
      userId: 7,
      username: 'admin',
      roles: ['admin', 'viewer'],
    })
    const store = useUserStore()
    expect(store.username).toBe('admin')
    expect(store.roles).toEqual(['admin', 'viewer'])
  })

  it('login 成功时存储 token 并拉取用户信息', async () => {
    vi.mocked(api.login).mockResolvedValue(ok({ accessToken: 'token-1', userId: 7, username: 'admin' }))
    vi.mocked(api.getCurrentUser).mockResolvedValue(ok({ userId: 7, username: 'admin', roles: ['admin'] }))
    vi.mocked(api.fetchPerms).mockResolvedValue(ok(['system:user:list']))

    const store = useUserStore()
    const res = await store.login({ username: 'admin', password: 'admin123' })

    expect(res.code).toBe(200)
    expect(res.data.accessToken).toBe('token-1')
    expect(auth.setToken).toHaveBeenCalledWith('token-1')
    expect(api.getCurrentUser).toHaveBeenCalled()
    expect(api.fetchPerms).toHaveBeenCalled()
  })

  it('login 失败时抛出错误', async () => {
    // 模拟后端返回业务失败（data 缺失，触发 store 抛错分支）
    vi.mocked(api.login).mockResolvedValue({
      code: 401,
      message: '用户名或密码错误',
      data: {} as any,
      timestamp: Date.now(),
    })

    const store = useUserStore()
    await expect(store.login({ username: 'admin', password: 'bad' })).rejects.toThrow('用户名或密码错误')
    expect(auth.setToken).not.toHaveBeenCalled()
  })

  it('logout 清空 token、用户信息与权限', async () => {
    vi.mocked(auth.getUser).mockReturnValue({ userId: 7, username: 'admin', roles: ['admin'] })
    vi.mocked(api.logout).mockResolvedValue(ok(null))

    const store = useUserStore()
    await store.logout()

    expect(auth.removeToken).toHaveBeenCalled()
    expect(store.token).toBe('')
    expect(store.perms.size).toBe(0)
    expect(Object.keys(store.userInfo).length).toBe(0)
  })
})

import axios, { type AxiosInstance, type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import { getToken, getUser, removeToken } from '@/auth'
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
    // 注入当前用户信息到 Header（供后端 SysLogAspect 提取操作人）
    const user = getUser()
    if (user) {
      if (user.userId) {
        config.headers['X-User-Id'] = String(user.userId)
      }
      if (user.username) {
        config.headers['X-User-Name'] = user.username
      }
    }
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
    // HTTP 状态 401（网关或下游服务直接返回）与业务体 code=401 同等处理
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

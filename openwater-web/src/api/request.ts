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
      // T1-R：quality 评审整改——业务 401 分支补 ElMessage 提示（与 HTTP 401 分支口径对称，原先仅静默跳登录）
      ElMessage.error('登录已过期，请重新登录')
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
// T1-R：quality 评审整改——默认导出砍除（grep 实证零消费方，业务一律具名 request；service 变量保留内部使用）

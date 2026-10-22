// OpenWater 适配（A2）：POST /api/system/auth/login → Result{data:{accessToken,...}}
// 备案（Step 10 编译门）：plan 块写默认导入 `import request from '@/api/request'`，
// 但默认导出为原始 AxiosInstance（泛型返回 AxiosResponse，无 code/message 字段——TS2339 实测）；
// 最小修正为具名 request（Promise<ApiResult<T>> 包装类型）。运行时拦截器两者同源。
import { request } from '@/api/request'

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

// P4-A1 恢复（Phase ④ Task 1）：自助改密 PUT /system/auth/password（body{oldPassword,newPassword}，
// 后端 AuthController.changePassword 已落地）。原占位函数在 api/user.ts 指向 /system/user/change-password
// （运行期 404，T5 决议 B-c 砍除）；本函数为恢复款，按新端点域安置于 auth 域本文件。
export function changePassword(data: { oldPassword: string; newPassword: string }) {
  return request<void>({ url: '/system/auth/password', method: 'put', data })
}

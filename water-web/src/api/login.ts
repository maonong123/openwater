import request from '@/api/request'

export interface LoginCredentials {
  username: string
  password: string
}

export interface LoginResponse {
  code: number
  message: string
  token: string
  data?: any
}

export function login(credentials: LoginCredentials): Promise<LoginResponse> {
  return request<LoginResponse>({
    url: '/user/user/login',
    method: 'post',
    data: credentials
  }).then((res: any) => res)
}

export function getCurrentUser(): Promise<any> {
  return request({
    url: '/user/user/me',
    method: 'get'
  })
}

export function logout(): Promise<any> {
  return request({
    url: '/user/user/logout',
    method: 'post'
  })
}

import { request } from './request'

export interface SysUserVO {
  id: string
  username: string
  nickname?: string
  phone?: string
  email?: string
  companyCode?: string
  status?: number
  createTime?: string
}

export function pageUsers(params: any) {
  return request({ url: '/user/user/admin/page', method: 'get', params })
}
export function saveUser(data: any) {
  return request({ url: '/user/user/admin/save', method: 'post', data })
}
export function resetUserPassword(id: string) {
  return request({ url: `/user/user/admin/reset-password/${id}`, method: 'post' })
}
export function updateUserStatus(id: string, status: number) {
  return request({ url: `/user/user/admin/status/${id}/${status}`, method: 'post' })
}
export function changePassword(data: { oldPassword: string; newPassword: string }) {
  return request({ url: '/user/user/change-password', method: 'put', data })
}

export function updateUserProfile(data: { nickname?: string; phone?: string; email?: string }) {
  return request({ url: '/user/user/update-profile', method: 'put', data })
}

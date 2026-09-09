import { request } from './request'

export interface Notice {
  id?: number | string
  title: string
  content?: string
  noticeType: number // 0公告 1通知
  publisher?: string
  createTime?: string
}

export function latestNotices(limit = 5) {
  return request<Notice[]>({ url: '/notice/notice/latest', method: 'get', params: { limit } })
}

export function saveNotice(data: Notice) {
  return request({ url: '/notice/notice/save', method: 'post', data })
}

export function deleteNotice(id: number | string) {
  return request({ url: `/notice/notice/delete/${id}`, method: 'post' })
}

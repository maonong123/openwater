import { request } from './request'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=NoticeController @RequestMapping("/api/ops/notice") 实码取证）：
 * - 已接：GET  /ops/notice/latest（@RequestParam limit，可空）
 * - 已接：POST /ops/notice/save（body Notice）
 * - 已接：POST /ops/notice/delete/{id}
 */

export interface Notice {
  id?: number | string
  title: string
  content?: string
  noticeType: number // 0公告 1通知
  publisher?: string
  createTime?: string
}

export function latestNotices(limit = 5) {
  return request<Notice[]>({ url: '/ops/notice/latest', method: 'get', params: { limit } })
}

export function saveNotice(data: Notice) {
  return request({ url: '/ops/notice/save', method: 'post', data })
}

export function deleteNotice(id: number | string) {
  return request({ url: `/ops/notice/delete/${id}`, method: 'post' })
}

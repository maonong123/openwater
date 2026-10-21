import { request } from './request'
import { downloadGet } from '@/utils/download'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=AlarmController @RequestMapping("/api/ops/alarm") 实码取证）：
 * - 已接：GET  /ops/alarm/page      （params: current/size/alarmType/level/status）
 * - 已接：GET  /ops/alarm/stats
 * - 已接：GET  /ops/alarm/timeliness
 * - 已接：POST /ops/alarm/scan
 * - 已接：POST /ops/alarm/handle/{id}（@RequestParam remark，可空）
 * - 已接：GET  /ops/alarm/export（T5 补：blob 下载 downloadGet 直连，params: alarmType/level/status；
 *          AlarmController L81~109 实码）
 */

export interface Alarm {
  id: string
  alarmType: string
  level: number
  title: string
  content: string
  bizNo: string
  companyCode?: string
  status: number
  handler?: string
  handlerRole?: string
  handleRemark?: string
  handleTime?: string
  createTime?: string
}

export function pageAlarms(params: any) {
  return request({
    url: '/ops/alarm/page',
    method: 'get',
    params
  })
}

export function alarmStats() {
  return request({
    url: '/ops/alarm/stats',
    method: 'get'
  })
}

export interface AlarmTimeliness {
  handledCount: number
  avgHandleHours: number
  within24Rate: number | null
  over48Pending: number
  byLevel: Array<{ level: number; levelName: string; count: number; avgHours: number | null }>
}

export function alarmTimeliness() {
  return request<AlarmTimeliness>({ url: '/ops/alarm/timeliness', method: 'get' })
}

export function scanAlarms() {
  return request({
    url: '/ops/alarm/scan',
    method: 'post'
  })
}

export function handleAlarm(id: string | number, remark: string) {
  return request({
    url: `/ops/alarm/handle/${String(id)}`,
    method: 'post',
    params: { remark }
  })
}

/** 导出报警 Excel（blob 下载；params 与 page 同形：alarmType/level/status，可空） */
export function exportAlarms(params: { alarmType?: string; level?: number; status?: number }) {
  return downloadGet('/api/ops/alarm/export', params, '报警列表.xlsx')
}

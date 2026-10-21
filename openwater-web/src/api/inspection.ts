import { request } from './request'
import { downloadGet } from '@/utils/download'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=InspectionController @RequestMapping("/api/ops/inspection") 实码取证）：
 * - 已接：GET  /ops/inspection/page（params: current/size/status/inspectType/keyword）
 * - 已接：POST /ops/inspection/create（body Inspection）
 * - 已接：POST /ops/inspection/finish/{id}（@RequestParam result，可空）
 * - 已接：POST /ops/inspection/report-abnormal/{id}（@RequestParam("desc")，必填）
 * - 已接：GET  /ops/inspection/stats
 * - 已接：GET  /ops/inspection/trend（@RequestParam days，可空）
 * - 已接：GET  /ops/inspection/export（T5 补：blob 下载 downloadGet 直连，params: inspectType/status/keyword；
 *          InspectionController L228~268 实码）
 */

export interface Inspection {
  id?: number | string
  inspectNo?: string
  inspectType: number // 1管网巡检 2表井巡检 3大表核查
  companyCode?: string
  inspector?: string
  planDate?: string
  address: string
  status: number // 0待巡检 1已完成 2异常上报
  result?: string
  abnormalDesc?: string
  orderNo?: string
  finishTime?: string
  createTime?: string
}

export function pageInspections(params: any) {
  return request({ url: '/ops/inspection/page', method: 'get', params })
}

export function createInspection(data: Partial<Inspection>) {
  return request({ url: '/ops/inspection/create', method: 'post', data })
}

export function finishInspection(id: number | string, result: string) {
  return request({ url: `/ops/inspection/finish/${id}`, method: 'post', params: { result } })
}

export function reportAbnormal(id: number | string, desc: string) {
  return request({ url: `/ops/inspection/report-abnormal/${id}`, method: 'post', params: { desc } })
}

export function inspectionStats() {
  return request<{ total: number; pending: number; finished: number; abnormal: number }>({
    url: '/ops/inspection/stats',
    method: 'get'
  })
}

export interface InspectionTrendPoint {
  date: string
  created: number
  finished: number
  abnormal: number
}

/** 巡检按日趋势（近 N 天） */
export function inspectionTrend(days = 14) {
  return request<InspectionTrendPoint[]>({ url: '/ops/inspection/trend', method: 'get', params: { days } })
}

/** 导出巡检任务 Excel（blob 下载；params 与 page 同形：inspectType/status/keyword，可空） */
export function exportInspections(params: { inspectType?: number; status?: number; keyword?: string }) {
  return downloadGet('/api/ops/inspection/export', params, '巡检任务.xlsx')
}

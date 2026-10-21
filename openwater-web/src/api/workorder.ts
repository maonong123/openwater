import { request } from './request'
import { downloadGet } from '@/utils/download'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=WorkOrderController @RequestMapping("/api/ops/workorder") 实码取证）：
 * - 已接：GET  /ops/workorder/page（params: current/size/status/orderType/keyword）
 * - 已接：POST /ops/workorder/create（body RepairOrder）
 * - 已接：POST /ops/workorder/dispatch/{id}（@RequestParam handler）
 * - 已接：POST /ops/workorder/finish/{id}（@RequestParam result，可空）
 * - 已接：GET  /ops/workorder/stats
 * - 已接：GET  /ops/workorder/timeliness
 * - 已接：GET  /ops/workorder/timeliness/trend（@RequestParam days，可空）
 * - 已接：GET  /ops/workorder/export（T5 补：blob 下载 downloadGet 直连，params: status/orderType/keyword；
 *          WorkOrderController L71~100 实码）
 */

export interface RepairOrder {
  id?: number | string
  orderNo?: string
  alarmId?: number | string | null
  orderType: number // 1故障维修 2现场复核 3催缴协办
  title: string
  description?: string
  priority: number // 1一般 2重要 3紧急
  status?: number // 0待派单 1处理中 2已完成
  companyCode?: string
  dispatcher?: string
  handler?: string
  result?: string
  dispatchTime?: string
  finishTime?: string
  createTime?: string
}

export function pageOrders(params: any) {
  return request({ url: '/ops/workorder/page', method: 'get', params })
}

export function createOrder(data: RepairOrder) {
  return request({ url: '/ops/workorder/create', method: 'post', data })
}

export function dispatchOrder(id: number | string, handler: string) {
  return request({ url: `/ops/workorder/dispatch/${id}`, method: 'post', params: { handler } })
}

export function finishOrder(id: number | string, result: string) {
  return request({ url: `/ops/workorder/finish/${id}`, method: 'post', params: { result } })
}

export function orderStats() {
  return request<{ pending: number; processing: number; finished: number; todayNew: number }>({
    url: '/ops/workorder/stats',
    method: 'get'
  })
}

export interface OrderTimeliness {
  dispatchedCount: number
  avgDispatchHours: number
  finishedCount: number
  avgFinishHours: number
  within24Rate: number | null
  over48Unfinished: number
}

export function orderTimeliness() {
  return request<OrderTimeliness>({ url: '/ops/workorder/timeliness', method: 'get' })
}

export interface OrderTrendPoint {
  date: string
  created: number
  finished: number
  avgFinishHours: number
}

/** 工单按日趋势（近 N 天） */
export function orderTimelinessTrend(days = 14) {
  return request<OrderTrendPoint[]>({ url: '/ops/workorder/timeliness/trend', method: 'get', params: { days } })
}

/** 导出维修工单 Excel（blob 下载；params 与 page 同形：status/orderType/keyword，可空） */
export function exportOrders(params: { status?: number; orderType?: number; keyword?: string }) {
  return downloadGet('/api/ops/workorder/export', params, '维修工单.xlsx')
}

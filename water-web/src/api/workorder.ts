import { request } from './request'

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
  return request({ url: '/workorder/workorder/page', method: 'get', params })
}

export function createOrder(data: RepairOrder) {
  return request({ url: '/workorder/workorder/create', method: 'post', data })
}

export function dispatchOrder(id: number | string, handler: string) {
  return request({ url: `/workorder/workorder/dispatch/${id}`, method: 'post', params: { handler } })
}

export function finishOrder(id: number | string, result: string) {
  return request({ url: `/workorder/workorder/finish/${id}`, method: 'post', params: { result } })
}

export function orderStats() {
  return request<{ pending: number; processing: number; finished: number; todayNew: number }>({
    url: '/workorder/workorder/stats',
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
  return request<OrderTimeliness>({ url: '/workorder/workorder/timeliness', method: 'get' })
}

export interface OrderTrendPoint {
  date: string
  created: number
  finished: number
  avgFinishHours: number
}

/** 工单按日趋势（近 N 天） */
export function orderTimelinessTrend(days = 14) {
  return request<OrderTrendPoint[]>({ url: '/workorder/workorder/timeliness/trend', method: 'get', params: { days } })
}

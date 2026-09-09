import { request } from './request'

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
  return request({ url: '/inspection/inspection/page', method: 'get', params })
}

export function createInspection(data: Partial<Inspection>) {
  return request({ url: '/inspection/inspection/create', method: 'post', data })
}

export function finishInspection(id: number | string, result: string) {
  return request({ url: `/inspection/inspection/finish/${id}`, method: 'post', params: { result } })
}

export function reportAbnormal(id: number | string, desc: string) {
  return request({ url: `/inspection/inspection/report-abnormal/${id}`, method: 'post', params: { desc } })
}

export function inspectionStats() {
  return request<{ total: number; pending: number; finished: number; abnormal: number }>({
    url: '/inspection/inspection/stats',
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
  return request<InspectionTrendPoint[]>({ url: '/inspection/inspection/trend', method: 'get', params: { days } })
}

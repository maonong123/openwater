import { request } from './request'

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
    url: '/alarm/alarm/page',
    method: 'get',
    params
  })
}

export function alarmStats() {
  return request({
    url: '/alarm/alarm/stats',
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
  return request<AlarmTimeliness>({ url: '/alarm/alarm/timeliness', method: 'get' })
}

export function scanAlarms() {
  return request({
    url: '/alarm/alarm/scan',
    method: 'post'
  })
}

export function handleAlarm(id: string | number, remark: string) {
  return request({
    url: `/alarm/alarm/handle/${String(id)}`,
    method: 'post',
    params: { remark }
  })
}

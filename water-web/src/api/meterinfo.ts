import { request } from './request'

export interface MeterInfo {
  id?: number | string
  meterNo: string
  meterModel?: string
  manufacturer?: string
  caliber?: string
  installDate?: string
  installAddress?: string
  customerNo?: string
  companyCode?: string
  status: number // 0在用 1停用 2故障 3已拆除 4已报废
  remark?: string
  createTime?: string
}

export interface MeterChange {
  oldMeterNo: string
  newMeterNo?: string
  customerNo?: string
  companyCode?: string
  changeType: number // 1换表 2维修 3拆表
  reason?: string
  operator?: string
  createTime?: string
}

export function pageMeters(params: any) {
  return request({ url: '/meterinfo/meterinfo/page', method: 'get', params })
}

export function saveMeter(data: MeterInfo) {
  return request({ url: '/meterinfo/meterinfo/save', method: 'post', data })
}

export function updateMeter(data: MeterInfo) {
  return request({ url: '/meterinfo/meterinfo/update', method: 'post', data })
}

export function updateMeterStatus(id: number | string, status: number) {
  return request({ url: `/meterinfo/meterinfo/status/${id}/${status}`, method: 'post' })
}

export function changeMeter(data: MeterChange) {
  return request({ url: '/meterinfo/meterinfo/change', method: 'post', data })
}

export function meterChanges(params: { customerNo?: string; meterNo?: string }) {
  return request<any>({ url: '/meterinfo/meterinfo/changes', method: 'get', params })
}

export function meterStats() {
  return request<{
    total: number; inUse: number; suspended: number; fault: number
    removed: number; scrapped: number; faultRate: number
  }>({ url: '/meterinfo/meterinfo/stats', method: 'get' })
}

import { request } from './request'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=MeterInfoController @RequestMapping("/api/asset/meter") 实码取证）：
 * - 已接：GET  /asset/meter/page（params: current/size/keyword/companyCode/status）
 * - 已接：POST /asset/meter/save（body MeterSaveRequest）
 * - 已接：POST /asset/meter/update（body MeterUpdateRequest）
 * - 已接：POST /asset/meter/status/{id}/{status}
 * - 已接：POST /asset/meter/change（body MeterChangeRequest）
 * - 已接：GET  /asset/meter/changes（params: customerNo/meterNo 可空 + current/size 默认 1/20）
 * - 已接：GET  /asset/meter/stats
 */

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
  /** 主键（雪花 Long 序列化为 string；T5 台账行键） */
  id?: number | string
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
  return request({ url: '/asset/meter/page', method: 'get', params })
}

export function saveMeter(data: MeterInfo) {
  return request({ url: '/asset/meter/save', method: 'post', data })
}

export function updateMeter(data: MeterInfo) {
  return request({ url: '/asset/meter/update', method: 'post', data })
}

export function updateMeterStatus(id: number | string, status: number) {
  return request({ url: `/asset/meter/status/${id}/${status}`, method: 'post' })
}

export function changeMeter(data: MeterChange) {
  return request({ url: '/asset/meter/change', method: 'post', data })
}

// P4-A3 备案（R-P4-2 唯一授权例外）：返回 List→PageResult<MeterChange>（服务端真分页，
// LIMIT 20 硬截断拆除；current/size 默认 1/20，size clamp 1..100）；
// 唯一消费方 changes.vue 已同步改真分页。
export interface PageResult<T> {
  total: number
  current: number
  size: number
  records: T[]
}

export function meterChanges(params: { customerNo?: string; meterNo?: string; current?: number; size?: number }) {
  return request<PageResult<MeterChange>>({ url: '/asset/meter/changes', method: 'get', params })
}

export function meterStats() {
  return request<{
    total: number; inUse: number; suspended: number; fault: number
    removed: number; scrapped: number; faultRate: number
  }>({ url: '/asset/meter/stats', method: 'get' })
}

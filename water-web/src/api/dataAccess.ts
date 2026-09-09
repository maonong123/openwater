import { request } from './request'
import type { DataAccessDTO, DataSyncRecord, PageResult } from '@/types'

export function reportData(data: DataAccessDTO) {
  return request<string>({
    url: '/data-center/data-access/report',
    method: 'post',
    data
  })
}

export function saveData(data: DataAccessDTO) {
  return request<number>({
    url: '/data-center/data-access/save',
    method: 'post',
    data
  })
}

export function pageSyncRecord(params: any) {
  return request<PageResult<DataSyncRecord>>({
    url: '/data-center/data-access/page',
    method: 'get',
    params
  })
}

export interface QualityData {
  days: number
  summary: { total: number; success: number; failed: number; successRate: number | null }
  trend: Array<{ date: string; total: number; success: number; failed: number }>
  byCompany: Array<{ companyCode: string; total: number; failed: number; records: number }>
  failReasons: Array<{ reason: string; count: number }>
}

/** 接入质量统计（近 N 天） */
export function accessQuality(days = 7) {
  return request<QualityData>({
    url: '/data-center/data-access/quality',
    method: 'get',
    params: { days }
  })
}

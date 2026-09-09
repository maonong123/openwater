import { request } from './request'
import axios from 'axios'
import { getToken, getUser } from '@/auth'

export interface ReportRow {
  month: string
  supply: number
  sold: number
  nrw: number | null
  receivable: number
  received: number
  recovery: number | null
  supplyYoY: number | null
  supplyMoM: number | null
  soldYoY: number | null
  soldMoM: number | null
}

export interface MonthlyReport {
  year: number
  rows: ReportRow[]
  summary: {
    totalSupply: number
    totalSold: number
    nrw: number | null
    totalReceivable: number
    totalReceived: number
    recovery: number | null
  }
}

export function monthlyReport(year: number) {
  return request<MonthlyReport>({
    url: '/report/report/monthly',
    method: 'get',
    params: { year }
  })
}

export interface DmaItem {
  companyCode: string
  companyName: string
  supply: number
  billed: number
  loss: number
  lossRate: number | null
}

export interface DmaBalance {
  month: string
  items: DmaItem[]
  balance: { supply: number; billed: number; loss: number; lossRate: number | null }
}

/** DMA 分区水量平衡（按供水公司，简化 IWA 口径） */
export function dmaBalance(params: { year?: number; month?: number }) {
  return request<DmaBalance>({
    url: '/report/report/dma-balance',
    method: 'get',
    params
  })
}

export interface WorkOrderReportRow {
  month: string
  created: number
  finished: number
  finishRate: number | null
}

export interface WorkOrderReport {
  year: number
  rows: WorkOrderReportRow[]
  summary: { total: number; finished: number; finishRate: number | null }
  byType: Record<string, number>
  bySource: Record<string, number>
}

/** 年度工单统计（按月、类型、来源） */
export function workorderReport(year: number) {
  return request<WorkOrderReport>({
    url: '/report/report/workorder-report',
    method: 'get',
    params: { year }
  })
}

/** 导出年度月度报表 Excel（blob 下载） */
export async function exportMonthlyReport(year: number) {
  const token = getToken()
  const user = getUser()
  const resp = await axios.get('/api/report/report/monthly/export', {
    responseType: 'blob',
    params: { year },
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(user?.userId ? { 'X-User-Id': String(user.userId) } : {}),
      ...(user?.username ? { 'X-User-Name': user.username } : {})
    },
    timeout: 60000
  })
  const cd = resp.headers['content-disposition'] || ''
  let filename = `monthly-report-${year}.xlsx`
  const m = cd.match(/filename\*?=(?:utf-8'')?([^;]+)/i)
  if (m) {
    try { filename = decodeURIComponent(m[1].replace(/"/g, '')) } catch { /* fallthrough */ }
  }
  const blob = new Blob([resp.data], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  URL.revokeObjectURL(url)
}

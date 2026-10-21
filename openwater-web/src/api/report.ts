import { request } from './request'
import { downloadGet } from '@/utils/download'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=ReportController @RequestMapping("/api/report") 实码取证）：
 * - 已接：GET /report/monthly（@RequestParam year，必填）
 * - 已接：GET /report/dma-balance（params: year/month，可空）
 * - 已接：GET /report/workorder-report（@RequestParam year，必填）
 * - 已接：GET /report/monthly/export（@RequestParam year；blob 下载；B2-6（T6）收敛 utils/download
 *   downloadGet 直连——内部仍 axios 直连不走拦截器，A1 口径不变，对齐 T5 三导出款）
 * 备案（A1）：blob 导出直连 axios——旧 X-User-Id/X-User-Name 头注入砍除，操作人由后端 OperLogAspect 取 SecurityContext。
 */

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
    url: '/report/monthly',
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
    url: '/report/dma-balance',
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

export interface ReportDistItem {
  name: string
  count: number
}

export interface WorkOrderReport {
  year: number
  rows: WorkOrderReportRow[]
  summary: { total: number; finished: number; finishRate: number | null }
  // T5 契约修正：后端 ReportController 实码返回 List<Map>（行 {name, count}，L340~366
  // byType 三类「故障维修/现场复核/催缴协办」、bySource 三类「报警转工单/巡检转工单/手工创建」），
  // 旧 Record<string, number> 声明与实码断裂（v-for 按 Record 迭代数组 → 渲染下标+[object Object]）。
  byType: ReportDistItem[]
  bySource: ReportDistItem[]
}

/** 年度工单统计（按月、类型、来源） */
export function workorderReport(year: number) {
  return request<WorkOrderReport>({
    url: '/report/workorder-report',
    method: 'get',
    params: { year }
  })
}

/** 导出年度月度报表 Excel（blob 下载）
 *  B2-6（T6）：收敛 utils/download downloadGet 同款（形参 url/params/fallbackName，async 返回 void；
 *  Content-Disposition 文件名解析/超时 60s 均与旧实现逐字等价），对齐 T5 exportAlarms/exportOrders/exportInspections 款） */
export function exportMonthlyReport(year: number) {
  return downloadGet('/api/report/monthly/export', { year }, `monthly-report-${year}.xlsx`)
}

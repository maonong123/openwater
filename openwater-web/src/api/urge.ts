import { request } from './request'
import axios from 'axios'
import { getToken } from '@/auth'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=UrgeController @RequestMapping("/api/billing/urge") 实码取证）：
 * - 已接：GET /billing/urge/page（params: current/size/keyword/companyCode）
 * - 已接：GET /billing/urge/export（params: keyword/companyCode，可空；blob 下载，axios 直连不走拦截器）
 * 备案（A1）：blob 导出直连 axios——旧 X-User-Id/X-User-Name 头注入砍除，操作人由后端 OperLogAspect 取 SecurityContext。
 */

export interface UrgeRow {
  billId: number
  billNo: string
  customerNo: string
  customerName: string
  address?: string
  companyCode?: string
  generateTime?: string
  usageAmount?: number
  totalAmount?: number
  paidAmount?: number
  unpaidAmount: number
  overdueDays: number
  lateFee: number
  totalDue: number
}

export function pageUrge(params: any) {
  return request({
    url: '/billing/urge/page',
    method: 'get',
    params
  })
}

/** 导出催缴单 Excel（blob 下载） */
export async function exportUrgeExcel(params: { keyword?: string; companyCode?: string }) {
  const token = getToken()
  const resp = await axios.get('/api/billing/urge/export', {
    responseType: 'blob',
    params,
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    timeout: 60000
  })
  const cd = resp.headers['content-disposition'] || ''
  let filename = '催缴单.xlsx'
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

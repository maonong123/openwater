import { request } from './request'
import axios from 'axios'
import { getToken } from '@/auth'
import type { Bill, PageResult } from '@/types'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=BillingController @RequestMapping("/api/billing") 实码取证）：
 * - 已接：GET  /billing/page（params: current/size/status）
 * - 已接：POST /billing/generate（body Bill）
 * - 已接：POST /billing/generate-batch（body List<Bill>）
 * - 已接：POST /billing/settle（@RequestParam billNo + paidAmount → params，非 body）
 * - 已接：GET  /billing/export（@RequestParam status，可空；blob 下载，axios 直连不走拦截器）
 * - 已接（T4 补，兑 T1 备案）：POST /billing/rollback（@RequestParam billNo + refundAmount 可空
 *   → params，非 body；BillingController.java L62~68 逐字取证）
 * 备案（A1）：blob 导出直连 axios——旧 X-User-Id/X-User-Name 头注入砍除，操作人由后端 OperLogAspect 取 SecurityContext。
 */

export function pageBilling(params: any) {
  return request<PageResult<Bill>>({
    url: '/billing/page',
    method: 'get',
    params
  })
}

export function generateBill(data: Bill) {
  return request<Bill>({
    url: '/billing/generate',
    method: 'post',
    data
  })
}

export function generateBatch(data: Bill[]) {
  return request<Bill[]>({
    url: '/billing/generate-batch',
    method: 'post',
    data
  })
}

export function settleBill(billNo: string, paidAmount: number) {
  return request<Bill>({
    url: '/billing/settle',
    method: 'post',
    params: { billNo, paidAmount }
  })
}

/**
 * 账单冲销/回滚（T4 接）：refundAmount 可空——后端 null→按 0 递减已缴金额
 * （BillingController L66 required=false；BillingServiceImpl L162）。
 */
export function rollbackBill(billNo: string, refundAmount?: number) {
  return request<Bill>({
    url: '/billing/rollback',
    method: 'post',
    params: refundAmount === undefined ? { billNo } : { billNo, refundAmount }
  })
}

/**
 * 导出账单为 Excel（blob 下载，不走统一响应拦截器）
 */
export async function exportBillingExcel(status?: number) {
  const token = getToken()
  const resp = await axios.get('/api/billing/export', {
    responseType: 'blob',
    params: status !== undefined && status !== null ? { status } : {},
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    timeout: 60000
  })
  const cd = resp.headers['content-disposition'] || ''
  let filename = '账单列表.xlsx'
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

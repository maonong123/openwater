import { request } from './request'
import axios from 'axios'
import { getToken, getUser } from '@/auth'
import type { Bill, PageResult } from '@/types'

export function pageBilling(params: any) {
  return request<PageResult<Bill>>({
    url: '/billing/billing/page',
    method: 'get',
    params
  })
}

export function generateBill(data: Bill) {
  return request<Bill>({
    url: '/billing/billing/generate',
    method: 'post',
    data
  })
}

export function generateBatch(data: Bill[]) {
  return request<Bill[]>({
    url: '/billing/billing/generate-batch',
    method: 'post',
    data
  })
}

export function settleBill(billNo: string, paidAmount: number) {
  return request<Bill>({
    url: '/billing/billing/settle',
    method: 'post',
    params: { billNo, paidAmount }
  })
}

/**
 * 导出账单为 Excel（blob 下载，不走统一响应拦截器）
 */
export async function exportBillingExcel(status?: number) {
  const token = getToken()
  const user = getUser()
  const resp = await axios.get('/api/billing/billing/export', {
    responseType: 'blob',
    params: status !== undefined && status !== null ? { status } : {},
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(user?.userId ? { 'X-User-Id': String(user.userId) } : {}),
      ...(user?.username ? { 'X-User-Name': user.username } : {})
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

import { request } from './request'
import axios from 'axios'
import { getToken, getUser } from '@/auth'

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
    url: '/urge/urge/page',
    method: 'get',
    params
  })
}

/** 导出催缴单 Excel（blob 下载） */
export async function exportUrgeExcel(params: { keyword?: string; companyCode?: string }) {
  const token = getToken()
  const user = getUser()
  const resp = await axios.get('/api/urge/urge/export', {
    responseType: 'blob',
    params,
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(user?.userId ? { 'X-User-Id': String(user.userId) } : {}),
      ...(user?.username ? { 'X-User-Name': user.username } : {})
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

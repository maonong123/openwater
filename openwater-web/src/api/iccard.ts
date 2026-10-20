import { request } from './request'
import axios from 'axios'
import { getToken } from '@/auth'
import type { IcCard, IcCardTrans, PageResult } from '@/types'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=IcCardController @RequestMapping("/api/payment/iccard") 实码取证）：
 * - 已接：GET  /payment/iccard/page（params: current/size）
 * - 已接：POST /payment/iccard/open（body IcCard）
 * - 已接：POST /payment/iccard/recharge（@RequestParam cardNo + amount → params，非 body）
 * - 已接：POST /payment/iccard/consume（@RequestParam cardNo + amount → params）
 * - 已接：POST /payment/iccard/report-loss（@RequestParam cardNo → params）
 * - 已接：GET  /payment/iccard/trans/page（params: current/size/cardNo）
 * - 已接：GET  /payment/iccard/trans/export（blob 下载，axios 直连不走拦截器）
 * 备案（A1）：blob 导出直连 axios——旧 X-User-Id/X-User-Name 头注入砍除，操作人由后端 OperLogAspect 取 SecurityContext。
 */

export function pageIcCard(params: any) {
  return request<PageResult<IcCard>>({
    url: '/payment/iccard/page',
    method: 'get',
    params
  })
}

export function openCard(data: IcCard) {
  return request<IcCard>({
    url: '/payment/iccard/open',
    method: 'post',
    data
  })
}

export function rechargeCard(cardNo: string, amount: number) {
  return request<IcCard>({
    url: '/payment/iccard/recharge',
    method: 'post',
    params: { cardNo, amount }
  })
}

export function consumeCard(cardNo: string, amount: number) {
  return request<IcCard>({
    url: '/payment/iccard/consume',
    method: 'post',
    params: { cardNo, amount }
  })
}

export function reportLoss(cardNo: string) {
  return request<IcCard>({
    url: '/payment/iccard/report-loss',
    method: 'post',
    params: { cardNo }
  })
}

export function pageCardTrans(params: any) {
  return request<PageResult<IcCardTrans>>({
    url: '/payment/iccard/trans/page',
    method: 'get',
    params
  })
}

/**
 * 导出IC卡资金流水为 Excel（blob 下载）
 */
export async function exportCardTransExcel() {
  const token = getToken()
  const resp = await axios.get('/api/payment/iccard/trans/export', {
    responseType: 'blob',
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    timeout: 60000
  })
  const cd = resp.headers['content-disposition'] || ''
  let filename = 'IC卡流水.xlsx'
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

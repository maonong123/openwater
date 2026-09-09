import { request } from './request'
import axios from 'axios'
import { getToken, getUser } from '@/auth'
import type { IcCard, IcCardTrans, PageResult } from '@/types'

export function pageIcCard(params: any) {
  return request<PageResult<IcCard>>({
    url: '/iccard/iccard/page',
    method: 'get',
    params
  })
}

export function openCard(data: IcCard) {
  return request<IcCard>({
    url: '/iccard/iccard/open',
    method: 'post',
    data
  })
}

export function rechargeCard(cardNo: string, amount: number) {
  return request<IcCard>({
    url: '/iccard/iccard/recharge',
    method: 'post',
    params: { cardNo, amount }
  })
}

export function consumeCard(cardNo: string, amount: number) {
  return request<IcCard>({
    url: '/iccard/iccard/consume',
    method: 'post',
    params: { cardNo, amount }
  })
}

export function reportLoss(cardNo: string) {
  return request<IcCard>({
    url: '/iccard/iccard/report-loss',
    method: 'post',
    params: { cardNo }
  })
}

export function pageCardTrans(params: any) {
  return request<PageResult<IcCardTrans>>({
    url: '/iccard/iccard/trans/page',
    method: 'get',
    params
  })
}

/**
 * 导出IC卡资金流水为 Excel（blob 下载）
 */
export async function exportCardTransExcel() {
  const token = getToken()
  const user = getUser()
  const resp = await axios.get('/api/iccard/iccard/trans/export', {
    responseType: 'blob',
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(user?.userId ? { 'X-User-Id': String(user.userId) } : {}),
      ...(user?.username ? { 'X-User-Name': user.username } : {})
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

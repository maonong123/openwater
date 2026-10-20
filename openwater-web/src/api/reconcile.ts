import { request } from './request'
import type { ReconcileRecord, PageResult } from '@/types'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=ReconcileController @RequestMapping("/api/payment/reconcile") 实码取证）：
 * - 已接：POST /payment/reconcile/run（body List<ReconcileRecord>）
 * - 已接：GET  /payment/reconcile/page（params: current/size/status）
 */

export function pageReconcile(params: any) {
  return request<PageResult<ReconcileRecord>>({
    url: '/payment/reconcile/page',
    method: 'get',
    params
  })
}

export function runReconcile(data: ReconcileRecord[]) {
  return request<ReconcileRecord[]>({
    url: '/payment/reconcile/run',
    method: 'post',
    data
  })
}

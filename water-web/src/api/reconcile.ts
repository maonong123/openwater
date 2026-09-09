import { request } from './request'
import type { ReconcileRecord, PageResult } from '@/types'

export function pageReconcile(params: any) {
  return request<PageResult<ReconcileRecord>>({
    url: '/reconcile/reconcile/page',
    method: 'get',
    params
  })
}

export function runReconcile(data: ReconcileRecord[]) {
  return request<ReconcileRecord[]>({
    url: '/reconcile/reconcile/run',
    method: 'post',
    data
  })
}

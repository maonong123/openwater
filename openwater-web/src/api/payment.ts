import { request } from './request'
import type { PaymentOrder, PageResult } from '@/types'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=PaymentController @RequestMapping("/api/payment") 实码取证）：
 * - 已接：GET  /payment/page（params: current/size/payStatus）
 * - 已接：POST /payment/create（body PaymentOrder）
 * - 已接：POST /payment/success（@RequestParam paymentNo + tradeNo → params，非 body）
 * - 已接：POST /payment/refund（@RequestParam paymentNo + amount（可空）→ params）
 */

export function pagePayment(params: any) {
  return request<PageResult<PaymentOrder>>({
    url: '/payment/page',
    method: 'get',
    params
  })
}

export function createPayment(data: PaymentOrder) {
  return request<PaymentOrder>({
    url: '/payment/create',
    method: 'post',
    data
  })
}

export function paySuccess(paymentNo: string, tradeNo: string) {
  return request<PaymentOrder>({
    url: '/payment/success',
    method: 'post',
    params: { paymentNo, tradeNo }
  })
}

export function refundPayment(paymentNo: string, amount: number) {
  return request<PaymentOrder>({
    url: '/payment/refund',
    method: 'post',
    params: { paymentNo, amount }
  })
}

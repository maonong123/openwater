import { request } from './request'
import type { PaymentOrder, PageResult } from '@/types'

export function pagePayment(params: any) {
  return request<PageResult<PaymentOrder>>({
    url: '/payment/payment/page',
    method: 'get',
    params
  })
}

export function createPayment(data: PaymentOrder) {
  return request<PaymentOrder>({
    url: '/payment/payment/create',
    method: 'post',
    data
  })
}

export function paySuccess(paymentNo: string, tradeNo: string) {
  return request<PaymentOrder>({
    url: '/payment/payment/success',
    method: 'post',
    params: { paymentNo, tradeNo }
  })
}

export function refundPayment(paymentNo: string, amount: number) {
  return request<PaymentOrder>({
    url: '/payment/payment/refund',
    method: 'post',
    params: { paymentNo, amount }
  })
}

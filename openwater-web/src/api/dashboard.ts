import { request } from './request'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=DashboardController @RequestMapping("/api/report/dashboard") 实码取证）：
 * - 已接：GET /report/dashboard/stats
 * - 已接：GET /report/dashboard/recent-bills
 * - 已接：GET /report/dashboard/recent-payments（T5 补：DashboardController L166~175 实码，
 *          Result<List<PaymentOrder>>，orderByDesc(create_time) LIMIT 10 实时不缓存）
 * - 已接：GET /report/dashboard/trend
 * - 已接：GET /report/dashboard/bill-status
 * - 已接：GET /report/dashboard/company-usage
 * - 已接：GET /report/dashboard/nrw
 *
 * T5 形态备案：company-usage 后端返回缓存 wrapper 本体 Map.of("items", list)
 * （DashboardController L269~271 按块口径，非裸 List）——页面消费须取 data.items。
 */

export function getDashboardStats() {
  return request({ url: '/report/dashboard/stats', method: 'get' })
}

export function getRecentBills() {
  return request({ url: '/report/dashboard/recent-bills', method: 'get' })
}

/** 最近支付记录（最近10条，实时不缓存） */
export function getRecentPayments() {
  return request({ url: '/report/dashboard/recent-payments', method: 'get' })
}

export function getTrend() {
  return request({ url: '/report/dashboard/trend', method: 'get' })
}

export function getBillStatus() {
  return request({ url: '/report/dashboard/bill-status', method: 'get' })
}

export function getCompanyUsage() {
  return request({ url: '/report/dashboard/company-usage', method: 'get' })
}

export function getNrw() {
  return request({ url: '/report/dashboard/nrw', method: 'get' })
}

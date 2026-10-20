import { request } from './request'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=DashboardController @RequestMapping("/api/report/dashboard") 实码取证）：
 * - 已接：GET /report/dashboard/stats
 * - 已接：GET /report/dashboard/recent-bills
 * - 已接：GET /report/dashboard/trend
 * - 已接：GET /report/dashboard/bill-status
 * - 已接：GET /report/dashboard/company-usage
 * - 已接：GET /report/dashboard/nrw
 * - 未接（T5 补）：GET /report/dashboard/recent-payments
 */

export function getDashboardStats() {
  return request({ url: '/report/dashboard/stats', method: 'get' })
}

export function getRecentBills() {
  return request({ url: '/report/dashboard/recent-bills', method: 'get' })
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

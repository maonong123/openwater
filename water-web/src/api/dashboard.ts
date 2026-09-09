import { request } from './request'

export function getDashboardStats() {
  return request({ url: '/dashboard/dashboard/stats', method: 'get' })
}

export function getRecentBills() {
  return request({ url: '/dashboard/dashboard/recent-bills', method: 'get' })
}

export function getTrend() {
  return request({ url: '/dashboard/dashboard/trend', method: 'get' })
}

export function getBillStatus() {
  return request({ url: '/dashboard/dashboard/bill-status', method: 'get' })
}

export function getCompanyUsage() {
  return request({ url: '/dashboard/dashboard/company-usage', method: 'get' })
}

export function getNrw() {
  return request({ url: '/dashboard/dashboard/nrw', method: 'get' })
}

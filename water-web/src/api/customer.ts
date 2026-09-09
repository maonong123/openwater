import { request } from './request'

export interface Customer {
  id?: string
  customerNo: string
  customerName: string
  phone?: string
  address?: string
  customerType: number // 1居民 2单位
  waterUseType: number // 1居民生活 2非居民 3特种
  companyCode?: string
  status: number // 0正常 1暂停 2销户
  remark?: string
  createTime?: string
}

export function pageCustomers(params: any) {
  return request({
    url: '/customer/customer/page',
    method: 'get',
    params
  })
}

export function saveCustomer(data: Customer) {
  return request({
    url: '/customer/customer/save',
    method: 'post',
    data
  })
}

export function updateCustomer(data: Customer) {
  return request({
    url: '/customer/customer/update',
    method: 'post',
    data
  })
}

export function updateCustomerStatus(id: string | number, status: number) {
  return request({
    url: `/customer/customer/status/${String(id)}/${status}`,
    method: 'post'
  })
}

export function deleteCustomer(id: string | number) {
  return request({
    url: `/customer/customer/delete/${String(id)}`,
    method: 'post'
  })
}

export function customerProfile(id: string | number) {
  return request({
    url: `/customer/customer/profile/${String(id)}`,
    method: 'get'
  })
}

/* ---------- 档案变更申请（过户/销户审批流） ---------- */

export interface CustomerApply {
  id?: number | string
  applyNo?: string
  customerId: number | string
  customerNo: string
  applyType: number // 1过户 2销户
  oldOwner?: string
  newOwner?: string
  newPhone?: string
  reason?: string
  status: number // 0待审核 1已通过 2已驳回
  applicant?: string
  auditor?: string
  auditRemark?: string
  auditTime?: string
  createTime?: string
}

export function pageCustomerApplies(params: any) {
  return request({ url: '/customer/customer/apply/page', method: 'get', params })
}

export function createCustomerApply(data: Partial<CustomerApply>) {
  return request({ url: '/customer/customer/apply/create', method: 'post', data })
}

export function auditCustomerApply(id: number | string, pass: boolean, remark?: string) {
  return request({ url: `/customer/customer/apply/audit/${id}`, method: 'post', params: { pass, remark } })
}

import { request } from './request'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=CustomerController @RequestMapping("/api/asset/customer") 实码取证）：
 * - 已接：GET     /asset/customer/page（params: current/size/keyword/companyCode/status）
 * - 已接：POST    /asset/customer/save（body CustomerSaveRequest）
 * - 已接：POST    /asset/customer/update（body CustomerUpdateRequest）
 * - 已接：POST    /asset/customer/status/{id}/{status}
 * - 已接：DELETE  /asset/customer/delete/{id}
 * - 已接：GET     /asset/customer/profile/{id}
 * - 已接：POST    /asset/customer/apply/create（body CustomerApplyCreateRequest）
 * - 已接：GET     /asset/customer/apply/page（params: current/size/status/applyType）
 * - 已接：POST    /asset/customer/apply/audit/{id}（body ApplyAuditRequest{approved,auditRemark}）
 * 备案：apply/audit 后端为 @RequestBody ApplyAuditRequest（approved/auditRemark），
 * 旧前端 params:{pass,remark} 形态不匹配——auditCustomerApply 已改 body 传值（A10 参数对齐）。
 * 备案（D-A2 第二波）：profile 返回扩至十段（customer/meters/changes/applies/meterReads +
 * bills/payments/icCards/icTrans，后者经 CustomerCrossDomainReader SPI 由 server 回装），
 * URL 零新增。
 */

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
    url: '/asset/customer/page',
    method: 'get',
    params
  })
}

export function saveCustomer(data: Customer) {
  return request({
    url: '/asset/customer/save',
    method: 'post',
    data
  })
}

export function updateCustomer(data: Customer) {
  return request({
    url: '/asset/customer/update',
    method: 'post',
    data
  })
}

export function updateCustomerStatus(id: string | number, status: number) {
  return request({
    url: `/asset/customer/status/${String(id)}/${status}`,
    method: 'post'
  })
}

export function deleteCustomer(id: string | number) {
  return request({
    url: `/asset/customer/delete/${String(id)}`,
    method: 'delete'
  })
}

export function customerProfile(id: string | number) {
  return request({
    url: `/asset/customer/profile/${String(id)}`,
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
  return request({ url: '/asset/customer/apply/page', method: 'get', params })
}

export function createCustomerApply(data: Partial<CustomerApply>) {
  return request({ url: '/asset/customer/apply/create', method: 'post', data })
}

// A10 参数对齐备案：后端 applyAudit(@RequestBody ApplyAuditRequest{approved,auditRemark})，
// 旧 params:{pass,remark} 改 body 映射（pass→approved, remark→auditRemark）。
export function auditCustomerApply(id: number | string, pass: boolean, remark?: string) {
  return request({ url: `/asset/customer/apply/audit/${id}`, method: 'post', data: { approved: pass, auditRemark: remark } })
}

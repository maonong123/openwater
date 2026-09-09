import { request } from './request'
import type { WaterCompany, PageResult } from '@/types'

// 供水公司管理
export function pageCompany(params: any) {
  return request<PageResult<WaterCompany>>({
    url: '/data-center/company/page',
    method: 'get',
    params
  })
}

export function listCompanyByLevel(level: number) {
  return request<WaterCompany[]>({
    url: `/data-center/company/level/${level}`,
    method: 'get'
  })
}

export function registerCompany(data: WaterCompany) {
  return request<boolean>({
    url: '/data-center/company/register',
    method: 'post',
    data
  })
}

export function updateCompany(data: WaterCompany) {
  return request<boolean>({
    url: '/data-center/company/update',
    method: 'put',
    data
  })
}

export function deleteCompany(id: string | number) {
  return request<boolean>({
    url: `/data-center/company/delete/${String(id)}`,
    method: 'post'
  })
}

export function updateCompanyStatus(id: string | number, status: number) {
  return request<boolean>({
    url: `/data-center/company/status/${String(id)}/${status}`,
    method: 'post'
  })
}

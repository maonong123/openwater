import { request } from './request'
import type { PageResult } from '@/types'

export interface FieldMapping {
  id?: string | number
  protocol: string
  dataType: string
  sourceField: string
  targetField: string
  transform: string
  enabled: number
  version?: number
}
export function pageFieldMappings(params: any) { return request<PageResult<FieldMapping>>({ url: '/data-center/field-mapping/page', method: 'get', params }) }
export function createFieldMapping(data: FieldMapping) { return request<number>({ url: '/data-center/field-mapping', method: 'post', data }) }
export function updateFieldMapping(id: string|number, data: Partial<FieldMapping>) { return request<void>({ url: `/data-center/field-mapping/${id}`, method: 'put', data }) }
export function deleteFieldMapping(id: string|number) { return request<void>({ url: `/data-center/field-mapping/${id}`, method: 'delete' }) }
export function toggleFieldMapping(id: string|number, enabled: number) { return request<void>({ url: `/data-center/field-mapping/${id}/enabled`, method: 'put', params: { enabled } }) }

import { request } from './request'

export interface DataLineage {
  id?: string | number
  batchNo: string
  companyCode?: string
  dataType?: string
  protocol?: string
  syncRecordId?: string | number
  targetEntity?: string
  targetBizNo?: string
  status: number
  failReason?: string
  nodeNo: number
  createTime?: string
}
export function queryLineage(params: { batchNo?: string; companyCode?: string }) {
  return request<DataLineage[]>({ url: '/data-center/data-lineage', method: 'get', params })
}

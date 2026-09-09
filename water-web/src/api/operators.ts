import { request } from './request'

export interface OperatorOption {
  userId: number | null
  userName: string
  roleName?: string
}

/** 操作人/人员选项（来自操作日志聚合，含职位） */
export function getOperatorOptions() {
  return request<OperatorOption[]>({ url: '/log/log/operators', method: 'get' })
}

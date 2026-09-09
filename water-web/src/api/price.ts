import { request } from './request'

export interface WaterPriceTier {
  id?: string
  tierName: string
  minTon: number
  maxTon?: number | null
  pricePerTon: number
  companyCode?: string | null
  status?: number
}

export function listPriceTiers(companyCode?: string) {
  return request<WaterPriceTier[]>({
    url: '/billing/price-tier/list',
    method: 'get',
    params: { companyCode }
  })
}

export function savePriceTier(data: WaterPriceTier) {
  return request<WaterPriceTier>({
    url: '/billing/price-tier/save',
    method: 'post',
    data
  })
}

export function deletePriceTier(id: string) {
  return request<void>({
    url: `/billing/price-tier/delete/${id}`,
    method: 'post'
  })
}

import { request } from './request'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=PriceTierController @RequestMapping("/api/metering/price-tier") 实码取证）：
 * - 已接：GET  /metering/price-tier/list（@RequestParam companyCode，可空）
 * - 已接：POST /metering/price-tier/save（body WaterPriceTier）
 * - 已接：POST /metering/price-tier/delete/{id}
 * - 读端盲区（T6-R）：listEnabled 仅启用档（status=1 过滤），停用档不可见（Phase ④ 读扩展候选）
 */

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
    url: '/metering/price-tier/list',
    method: 'get',
    params: { companyCode }
  })
}

export function savePriceTier(data: WaterPriceTier) {
  return request<WaterPriceTier>({
    url: '/metering/price-tier/save',
    method: 'post',
    data
  })
}

export function deletePriceTier(id: string) {
  return request<void>({
    url: `/metering/price-tier/delete/${id}`,
    method: 'post'
  })
}

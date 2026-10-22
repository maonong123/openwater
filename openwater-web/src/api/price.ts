import { request } from './request'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=PriceTierController @RequestMapping("/api/metering/price-tier") 实码取证）：
 * - 已接：GET  /metering/price-tier/list（@RequestParam companyCode 可空；P4-A2 扩 status 可空——null/缺省=仅启用，0=停用档，1=启用档）
 * - 已接：POST /metering/price-tier/save（body WaterPriceTier）
 * - 已接：POST /metering/price-tier/delete/{id}
 * - 读路径盲区已收口（Phase ④ P4-A2）：list 扩 status 参，停用档可见，再启用走既有编辑弹窗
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

export function listPriceTiers(companyCode?: string, status?: number) {
  return request<WaterPriceTier[]>({
    url: '/metering/price-tier/list',
    method: 'get',
    params: { companyCode, status }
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

import { request } from './request'
import axios from 'axios'
import { getToken } from '@/auth'
import type { MeterReadRecord, PageResult } from '@/types'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=MeterReadController @RequestMapping("/api/metering/meter") 实码取证）：
 * - 已接：GET  /metering/meter/page（params: current/size/companyCode/status）
 * - 已接：POST /metering/meter/submit（body MeterReadRecord）
 * - 已接：POST /metering/meter/mark-normal/{id}
 * - 已接：GET  /metering/meter/export（blob 下载，axios 直连不走拦截器）
 * - 已接：POST /metering/meter/import（multipart file；axios 直连不走拦截器）
 * - 已接：GET  /metering/meter/template（blob 下载，axios 直连不走拦截器）
 * - 已接：GET  /metering/meter/anomaly-count（T3 补接：后端实有 MeterReadController#anomalyCount→Result<Long>，页面头部角标消费）
 * 备案（A1）：blob/上传直连 axios——旧 X-User-Id/X-User-Name 头注入砍除，操作人由后端 OperLogAspect 取 SecurityContext。
 */

export function pageMeter(params: any) {
  return request<PageResult<MeterReadRecord>>({
    url: '/metering/meter/page',
    method: 'get',
    params
  })
}

export function submitMeterRead(data: MeterReadRecord) {
  return request<MeterReadRecord>({
    url: '/metering/meter/submit',
    method: 'post',
    data
  })
}

/** 仅异常记录可标记正常 */
export function markNormal(id: string | number) {
  return request({ url: `/metering/meter/mark-normal/${String(id)}`, method: 'post' })
}

/** 异常抄表记录数（T3 补接：页面头部角标消费；后端 Result<Long>，Long→String 序列化故消费端 Number() 兜底） */
export function meterAnomalyCount() {
  return request<number>({ url: '/metering/meter/anomaly-count', method: 'get' })
}

/**
 * 导出抄表记录为 Excel（blob 下载，不走统一响应拦截器）
 */
export async function exportMeterExcel() {
  const token = getToken()
  const resp = await axios.get('/api/metering/meter/export', {
    responseType: 'blob',
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    timeout: 60000
  })
  // 从 Content-Disposition 提取文件名（后端 header: attachment;filename*=utf-8''xxx.xlsx）
  const cd = resp.headers['content-disposition'] || ''
  let filename = '抄表记录.xlsx'
  const m = cd.match(/filename\*?=(?:utf-8'')?([^;]+)/i)
  if (m) {
    try { filename = decodeURIComponent(m[1].replace(/"/g, '')) } catch { filename = '抄表记录.xlsx' }
  }
  // 触发浏览器下载
  const blob = new Blob([resp.data], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  URL.revokeObjectURL(url)
}

/**
 * 从 Excel 导入抄表记录（multipart 上传）
 */
export async function importMeterExcel(file: File) {
  const token = getToken()
  const fd = new FormData()
  fd.append('file', file)
  const resp = await axios.post('/api/metering/meter/import', fd, {
    headers: {
      'Content-Type': 'multipart/form-data',
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    timeout: 60000
  })
  const res = resp.data
  if (res.code !== 200) {
    throw new Error(res.message || '导入失败')
  }
  return res.data as number
}

/**
 * 下载导入模板（空 Excel，含表头和示例行）
 */
export async function downloadMeterTemplate() {
  const token = getToken()
  const resp = await axios.get('/api/metering/meter/template', {
    responseType: 'blob',
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    timeout: 60000
  })
  const blob = new Blob([resp.data], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = '抄表导入模板.xlsx'
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  URL.revokeObjectURL(url)
}

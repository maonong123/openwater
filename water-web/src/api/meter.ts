import { request } from './request'
import axios from 'axios'
import { getToken, getUser } from '@/auth'
import type { MeterReadRecord, PageResult } from '@/types'

export function pageMeter(params: any) {
  return request<PageResult<MeterReadRecord>>({
    url: '/meter/meter/page',
    method: 'get',
    params
  })
}

export function submitMeterRead(data: MeterReadRecord) {
  return request<MeterReadRecord>({
    url: '/meter/meter/submit',
    method: 'post',
    data
  })
}

/** 仅异常记录可标记正常 */
export function markNormal(id: string | number) {
  return request({ url: `/meter/meter/mark-normal/${String(id)}`, method: 'post' })
}

/**
 * 导出抄表记录为 Excel（blob 下载，不走统一响应拦截器）
 */
export async function exportMeterExcel() {
  const token = getToken()
  const user = getUser()
  const resp = await axios.get('/api/meter/meter/export', {
    responseType: 'blob',
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(user?.userId ? { 'X-User-Id': String(user.userId) } : {}),
      ...(user?.username ? { 'X-User-Name': user.username } : {})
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
  const user = getUser()
  const fd = new FormData()
  fd.append('file', file)
  const resp = await axios.post('/api/meter/meter/import', fd, {
    headers: {
      'Content-Type': 'multipart/form-data',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(user?.userId ? { 'X-User-Id': String(user.userId) } : {}),
      ...(user?.username ? { 'X-User-Name': user.username } : {})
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
  const user = getUser()
  const resp = await axios.get('/api/meter/meter/template', {
    responseType: 'blob',
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(user?.userId ? { 'X-User-Id': String(user.userId) } : {}),
      ...(user?.username ? { 'X-User-Name': user.username } : {})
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

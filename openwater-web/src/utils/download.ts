import axios from 'axios'
import { getToken } from '@/auth'

/**
 * 通用 Excel 导出下载：GET blob + Content-Disposition 文件名解析
 * T1-R：quality 评审整改——X-User-Id/X-User-Name 头注入砍除（A1 口径统一：操作人由后端 OperLogAspect 取 SecurityContext，旧网关透传头死码）
 */
export async function downloadGet(url: string, params: any = {}, fallbackName = '导出.xlsx') {
  const token = getToken()
  const resp = await axios.get(url, {
    responseType: 'blob',
    params,
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    timeout: 60000
  })
  const cd = resp.headers['content-disposition'] || ''
  let filename = fallbackName
  const m = cd.match(/filename\*?=(?:utf-8'')?([^;]+)/i)
  if (m) {
    try { filename = decodeURIComponent(m[1].replace(/"/g, '')) } catch { /* fallthrough */ }
  }
  const blob = new Blob([resp.data], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' })
  const url2 = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url2
  a.download = filename
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  URL.revokeObjectURL(url2)
}

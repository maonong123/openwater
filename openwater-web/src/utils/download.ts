import axios from 'axios'
import { getToken, getUser } from '@/auth'

/**
 * 通用 Excel 导出下载：GET blob + Content-Disposition 文件名解析
 */
export async function downloadGet(url: string, params: any = {}, fallbackName = '导出.xlsx') {
  const token = getToken()
  const user = getUser()
  const resp = await axios.get(url, {
    responseType: 'blob',
    params,
    headers: {
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(user?.userId ? { 'X-User-Id': String(user.userId) } : {}),
      ...(user?.username ? { 'X-User-Name': user.username } : {})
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

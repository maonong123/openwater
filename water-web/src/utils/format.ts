/** ISO 时间转 YYYY-MM-DD HH:mm:ss（兼容后端 LocalDateTime 序列化带 T） */
export function fmtTime(v?: string | null) {
  return v ? String(v).replace('T', ' ').slice(0, 19) : '-'
}

/** 金额显示：千分位 + 两位小数 */
export function fmtMoney(v?: number | string | null) {
  if (v === null || v === undefined || v === '') return '-'
  const n = Number(v)
  if (Number.isNaN(n)) return String(v)
  return n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

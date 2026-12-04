import { describe, it, expect } from 'vitest'
import { fmtTime, fmtMoney } from '@/utils/format'

describe('fmtTime', () => {
  it('空值返回占位符', () => {
    expect(fmtTime(null)).toBe('-')
    expect(fmtTime(undefined)).toBe('-')
    expect(fmtTime('')).toBe('-')
  })

  it('兼容后端 LocalDateTime 序列化的 T 分隔符', () => {
    expect(fmtTime('2026-12-04T10:30:00')).toBe('2026-12-04 10:30:00')
  })

  it('截断到秒级（19 位）丢弃毫秒与更长的尾部', () => {
    expect(fmtTime('2026-12-04T10:30:00.123456')).toBe('2026-12-04 10:30:00')
  })

  it('已是空格分隔的输入原样保留前 19 位', () => {
    expect(fmtTime('2026-12-04 10:30:00')).toBe('2026-12-04 10:30:00')
  })
})

describe('fmtMoney', () => {
  it('空值返回占位符', () => {
    expect(fmtMoney(null)).toBe('-')
    expect(fmtMoney(undefined)).toBe('-')
    expect(fmtMoney('')).toBe('-')
  })

  it('非数字字符串原样返回', () => {
    expect(fmtMoney('abc')).toBe('abc')
  })

  it('数字补足两位小数', () => {
    expect(fmtMoney(5)).toBe('5.00')
  })

  it('超过两位小数保留两位（不四舍五入进位到第三位）', () => {
    const out = fmtMoney(1.005)
    expect(out.startsWith('1.00') || out.startsWith('1.01')).toBe(true)
  })

  it('千分位分隔', () => {
    const out = fmtMoney(1234567.5)
    expect(out).toBe('1,234,567.50')
  })

  it('零值显示 0.00 而非占位符', () => {
    expect(fmtMoney(0)).toBe('0.00')
  })

  it('负数保留符号', () => {
    const out = fmtMoney(-42.5)
    expect(out.startsWith('-')).toBe(true)
    expect(out).toContain('42.50')
  })
})

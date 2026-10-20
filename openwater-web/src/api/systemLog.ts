import { request } from './request'

/**
 * OpenWater A10 对账备案（Step 6 T1-R；事实源=LogQueryController @RequestMapping("/api/system/log") 实码取证）：
 * - 已接：GET /system/log/oper-page  （params: current/size/module/username/success）→ PageResult<SysOperLog>
 * - 已接：GET /system/log/login-page （params: current/size/username/success）→ PageResult<SysLoginLog>
 * - 备案：旧 log 页死端点 /log/log/page|modules|operators|export 后端无对应（T1-R 评审整改）；
 *   oper-page 列表字段以实体 SysOperLog 真值为准（module/action/target/ip/costMs/success/createTime/username）。
 */

/** 对齐后端 org.openwater.system.entity.SysOperLog（雪花 Long 序列化为 string） */
export interface SysOperLog {
  id: string
  userId: string | null
  username: string | null
  module: string | null
  action: string | null
  target: string | null
  ip: string | null
  costMs: number | null
  success: number | null
  createTime: string | null
}

export function operPage(params: {
  current?: number
  size?: number
  module?: string
  username?: string
  success?: number
}) {
  return request({
    url: '/system/log/oper-page',
    method: 'get',
    params
  })
}

export function loginPage(params: {
  current?: number
  size?: number
  username?: string
  success?: number
}) {
  return request({
    url: '/system/log/login-page',
    method: 'get',
    params
  })
}

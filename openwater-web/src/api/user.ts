import { request } from './request'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=UserAdminController @RequestMapping("/api/system/user") 实码取证）：
 * - 已接：GET    /system/user/page（params: current/size/username）
 * - 已接：POST   /system/user（body UserSaveRequest——新增用户，注意无 /save 子路径）
 * - 已接：PUT    /system/user（body UserUpdateRequest——更新用户，注意无 /update 子路径）
 * - 已接：DELETE /system/user/delete/{id} → 实码为 DELETE /system/user/{id}（无 /delete 子路径）
 * - 已接：PUT    /system/user/{id}/password（body PasswordResetRequest{newPassword}，管理员重置）
 * - 无后端端点（占位备案，调用点 MainLayout 修改密码弹窗 / profile 页，T2/T5 甄别处置）：
 *   change-password、update-profile、status/{id}/{status}（UserAdminController 无此三端点）
 * - 备案（R35）：resetUserPassword 保持旧签名（id 单参）→ 固定值 '123456' 重置（后端注释自认旧流程=固定值重置）；
 *   Task 2 页面甄别时再议改双参签名。
 * - 供 T2 参考的后端同域路由实查：/api/system/menu/tree(GET)+/{id}(DELETE)、/api/system/role/list(GET)
 *   +/{id}(DELETE)+/{id}/menus(PUT)、/api/system/dept/tree(GET)+/{id}(DELETE)、/api/system/dict/by-type/{type}(GET)，
 *   /api/system/log/oper-page|login-page（LogQueryController）。
 */

export interface SysUserVO {
  id: string
  username: string
  nickname?: string
  phone?: string
  // A3/A10 适配：OpenWater UserVO 实发字段 mobile/deptId；roles[] 由 /system/auth/profile 返回
  mobile?: string
  deptId?: number
  roles?: string[]
  email?: string
  companyCode?: string
  status?: number
  createTime?: string
}

export function pageUsers(params: any) {
  return request({ url: '/system/user/page', method: 'get', params })
}
export function saveUser(data: any) {
  return request({ url: '/system/user', method: 'post', data })
}
// A10：新增 PUT /system/user（UserAdminController.update 实码；供 T2 页面编辑态消费）
export function updateUser(data: any) {
  return request({ url: '/system/user', method: 'put', data })
}
// A10 备案：后端为 DELETE /system/user/{id}（无 /delete 子路径），供 T2 消费
export function deleteUser(id: string | number) {
  return request({ url: `/system/user/${id}`, method: 'delete' })
}
// A10 备案：后端 PUT /system/user/{id}/password body{newPassword}；旧签名（id 单参+固定值重置）保留，
// 固定值 '123456' 与后端 R35 注释「旧管理员流程固定值重置」对齐；Task 2 再议双参化。
export function resetUserPassword(id: string | number) {
  return request({ url: `/system/user/${id}/password`, method: 'put', data: { newPassword: '123456' } })
}
// T2 备案：后端 UserAdminController 无 status 端点——user/index.vue 调用点已砍除（页面操作列备案注释），
// 本占位函数无消费点保留（Phase ③ 债务：若需启停走 PUT /system/user 的 status 字段）。
export function updateUserStatus(id: string | number, status: number) {
  return request({ url: `/system/user/status/${id}/${status}`, method: 'post' })
}
// A10 备案：后端无自助改密端点——占位保留（MainLayout 修改密码弹窗调用点，编译面不破），
// 运行期 404，Task 2/T5 甄别处置。
export function changePassword(data: { oldPassword: string; newPassword: string }) {
  return request({ url: '/system/user/change-password', method: 'put', data })
}
// A10 备案：后端无 update-profile 端点——占位保留（profile/index.vue 调用点），运行期 404，Task 5 甄别处置。
export function updateUserProfile(data: { nickname?: string; phone?: string; email?: string }) {
  return request({ url: '/system/user/update-profile', method: 'put', data })
}

/* ---------- 操作人/人员选项（operators.ts 平移安置） ---------- */
// A10 备案：旧 operators.ts（GET /log/log/operators）随砍除清单删除——OpenWater 后端无操作日志聚合端点。
// 直调安置（Task 5「改直调或砍引用」口径的 api 层落实）：GET /system/user/page 取用户映射旧
// OperatorOption 形状 {userId,userName,roleName}；operator 角色调此端点 403 → 页面 .catch 静默（旧等价）。
// inspection/workorder 页面 import 已改指本文件；Task 5 页面甄别复核。
export interface OperatorOption {
  userId: number | null
  userName: string
  roleName?: string
}

export async function getOperatorOptions() {
  const res = await pageUsers({ current: 1, size: 100 })
  const records: any[] = res.data?.records || []
  const data: OperatorOption[] = records.map((u: any) => ({
    userId: u.id ?? null,
    userName: u.nickname || u.username,
    roleName: (u.roles || [])[0]
  }))
  return { code: res.code, message: res.message, timestamp: res.timestamp, data }
}

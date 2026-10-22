import { request } from './request'

/**
 * OpenWater A10 对账备案（Step 6 T1；事实源=UserAdminController @RequestMapping("/api/system/user") 实码取证）：
 * - 已接：GET    /system/user/page（params: current/size/username）
 * - 已接：POST   /system/user（body UserSaveRequest——新增用户，注意无 /save 子路径）
 * - 已接：PUT    /system/user（body UserUpdateRequest——更新用户，注意无 /update 子路径）
 * - 已接：DELETE /system/user/delete/{id} → 实码为 DELETE /system/user/{id}（无 /delete 子路径）
 * - 已接：PUT    /system/user/{id}/password（body PasswordResetRequest{newPassword}，管理员重置）
 * - 已处置（T5 决议 B-c/B-d）：后端无自助改密/改资料端点（grep 全仓取证，module-system 仅
 *   PUT /system/user/{id}/password 管理员重置@PreAuthorize system:user:resetPassword）——
 *   MainLayout 修改密码弹窗+入口、profile 页编辑资料弹窗均已砍除（只读展示保留），
 *   change-password / update-profile 两占位函数本文件删除（原指向 /system/user/change-password、
 *   /system/user/update-profile 运行期恒 404）；P4-A1（Phase ④ Task 1）改密已按实码重接——
 *   安置于 api/login.ts changePassword（新端点 PUT /system/auth/password）；update-profile 仍未恢复
 * - T5：死端点占位函数 updateUserStatus（POST /system/user/status/{id}/{status}，UserAdminController
 *   无此端点）删除——启停改走 PUT /system/user 的 status 字段（UserUpdateRequest 实码含 status，
 *   partial patch 语义；user 页操作列启停入口已挂）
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
// T5（B2-4）：占位死端点函数 updateUserStatus（POST /system/user/status/{id}/{status}，后端无对应）
// 随启停实现删除——启停改走 updateUser 的 status 字段（UserUpdateRequest 实码含 status，
// partial patch 语义），user 页操作列启停入口已挂（v-perms system:user:update）。
// T5 决议（B-c/B-d）：changePassword / updateUserProfile 两占位函数砍除（后端无对应端点，
// 运行期恒 404；消费点 MainLayout 弹窗与 profile 编辑弹窗已同步砍除——处置成文见上文件头备案）。
// P4-A1（Phase ④ Task 1）：改密已按实码重接于 api/login.ts（PUT /system/auth/password）；
// update-profile 仍待后端补端点。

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

import { request } from './request'

/**
 * OpenWater A10 对账备案（Phase ③ T4；事实源=RoleAdminController @RequestMapping("/api/system/role") 实码取证）：
 * - 已接：GET    /system/role/list → List<RoleVO>（全量含停用，无分页端点——role 页不挂分页）
 * - 已接：POST   /system/role（body RoleSaveRequest——新增，注意无 /save 子路径）
 * - 已接：PUT    /system/role（body RoleSaveRequest——更新，PUT 时 body.id 必填；字段 null=不改）
 * - 已接：DELETE /system/role/{id}（逻辑删除；role_menu/user_role 关联行保留——R36 申报）
 * - 已接：PUT    /system/role/{id}/menus（body RoleMenusRequest{menuIds}——角色授权菜单；
 *          权限码绑 system:role:update，seed 无 assign 独立 perm（controller javadoc 备案）；
 *          后端无「角色已授权 menuIds」读端点——role 页授权弹窗不回显现状，覆盖写语义页面警示）
 * - V2__seed 权限码（32xx 段逐字）：3200 角色管理 system:role:list / 3211 角色新增
 *   system:role:create / 3212 角色编辑 system:role:update / 3213 角色删除 system:role:delete
 */

/** 对齐后端 org.openwater.system.vo.RoleVO（实体 Long 经 ToStringSerializer 序列化为 string） */
export interface RoleVO {
  id: string
  name: string
  code: string
  remark: string | null
  sort: number | null
  status: number | null
}

/** 对齐后端 org.openwater.system.dto.RoleSaveRequest（name/code 必填；缺省 sort=0、status=1） */
export interface RoleSaveRequest {
  id?: string | null
  name: string
  code: string
  remark?: string | null
  sort?: number | null
  status?: number | null
}

export function listRoles() {
  return request<RoleVO[]>({ url: '/system/role/list', method: 'get' })
}

export function createRole(data: RoleSaveRequest) {
  return request({ url: '/system/role', method: 'post', data })
}

export function updateRole(data: RoleSaveRequest) {
  return request({ url: '/system/role', method: 'put', data })
}

export function deleteRole(id: string | number) {
  return request({ url: `/system/role/${id}`, method: 'delete' })
}

// 后端 PUT /role/{id}/menus body{menuIds}；menuIds null=清空授权（重置语义）、空数组同样写零行=清空
// （RoleServiceImpl.assignMenus 实码），重复 id 后端去重（幂等写）
export function assignRoleMenus(id: string | number, menuIds: string[]) {
  return request({ url: `/system/role/${id}/menus`, method: 'put', data: { menuIds } })
}

// P4-A4 授权回显：GET /role/{id}/menus → Result<List<Long>>（sys_role_menu 读，空授权=空列表）
export function getRoleMenus(id: string | number) {
  return request<number[]>({ url: `/system/role/${id}/menus`, method: 'get' })
}

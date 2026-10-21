import { request } from './request'

/**
 * OpenWater A10 对账备案（Phase ③ T4；事实源=MenuAdminController @RequestMapping("/api/system/menu") 实码取证）：
 * - 已接：GET    /system/menu/tree → List<AdminMenuTreeVO>（管理树含 BUTTON 与隐藏/停用节点，R31；
 *          区别于 /auth/routes 前端路由树；root=0，兄弟按 sort 全局序，断链/自指兜底为根）
 * - 已接：POST   /system/menu（body MenuSaveRequest——新增，注意无 /save 子路径；parentId 缺省 0=根）
 * - 已接：PUT    /system/menu（body MenuSaveRequest——更新，PUT 时 body.id 必填；字段 null=不改，
 *          环校验（父==自身/祖先链回环）在 MenuServiceImpl R33）
 * - 已接：DELETE /system/menu/{id}（逻辑删除）
 * - V2__seed 权限码（33xx 段逐字）：3300 菜单管理 system:menu:list / 3311 菜单新增
 *   system:menu:create / 3312 菜单编辑 system:menu:update / 3313 菜单删除 system:menu:delete
 */

/** menuType HTTP 面为枚举 name（R27 序列化契约：DIR/MENU/BUTTON；落库 1/2/3 整数，两通道不互转） */
export type MenuType = 'DIR' | 'MENU' | 'BUTTON'

/** 对齐后端 org.openwater.system.vo.AdminMenuTreeVO（实体 Long 经 ToStringSerializer 序列化为 string） */
export interface AdminMenuTreeVO {
  id: string
  parentId: string
  name: string
  path: string | null
  component: string | null
  icon: string | null
  sort: number | null
  menuType: MenuType
  perm: string | null
  visible: number | null
  status: number | null
  children?: AdminMenuTreeVO[]
}

/** 对齐后端 org.openwater.system.dto.MenuSaveRequest（name 必填；parentId 缺省 0；visible/status 缺省 1；sort 缺省 0） */
export interface MenuSaveRequest {
  id?: string | null
  parentId?: string | null
  name: string
  path?: string | null
  component?: string | null
  icon?: string | null
  sort?: number | null
  menuType?: MenuType
  perm?: string | null
  visible?: number | null
  status?: number | null
}

export function menuTree() {
  return request<AdminMenuTreeVO[]>({ url: '/system/menu/tree', method: 'get' })
}

export function createMenu(data: MenuSaveRequest) {
  return request({ url: '/system/menu', method: 'post', data })
}

export function updateMenu(data: MenuSaveRequest) {
  return request({ url: '/system/menu', method: 'put', data })
}

export function deleteMenu(id: string | number) {
  return request({ url: `/system/menu/${id}`, method: 'delete' })
}

import { request } from './request'

/**
 * OpenWater A10 对账备案（Step 6 T2；事实源=DeptAdminController @RequestMapping("/api/system/dept") 实码取证）：
 * - 已接：GET /system/dept/tree → List<DeptTreeVO>（R32：含停用部门，管理面需可见）
 * - 已接（Phase ③ T4）：POST /system/dept、PUT /system/dept（body DeptSaveRequest；parentId 缺省 0=根、
 *   字段 null=不改）、DELETE /system/dept/{id}（逻辑删除）——部门管理页（views/system/dept）消费；
 *   环校验（父==自身/祖先链回环）在 DeptServiceImpl R33 实码
 * - V2__seed 权限码（34xx 段逐字）：3400 部门管理 system:dept:list / 3411 部门新增
 *   system:dept:create / 3412 部门编辑 system:dept:update / 3413 部门删除 system:dept:delete
 * - T2 消费点：user/index.vue 新增用户表单部门选择（UserSaveRequest 四列 NOT NULL 之一 deptId 必填，
 *   UserServiceImpl.create 实码「部门不能为空」前置校验）。
 */

/** 对齐后端 org.openwater.system.vo.DeptTreeVO（雪花 Long 序列化为 string） */
export interface DeptTreeNode {
  id: string
  parentId: string | null
  name: string
  sort: number | null
  status: number | null
  children?: DeptTreeNode[]
}

export function deptTree() {
  return request<DeptTreeNode[]>({
    url: '/system/dept/tree',
    method: 'get'
  })
}

/** 对齐后端 org.openwater.system.dto.DeptSaveRequest（name 必填；parentId 缺省 0=根，V2 seed 单组织+多部门树口径） */
export interface DeptSaveRequest {
  id?: string | null
  parentId?: string | null
  name: string
  sort?: number | null
  status?: number | null
}

export function createDept(data: DeptSaveRequest) {
  return request({ url: '/system/dept', method: 'post', data })
}

export function updateDept(data: DeptSaveRequest) {
  return request({ url: '/system/dept', method: 'put', data })
}

export function deleteDept(id: string | number) {
  return request({ url: `/system/dept/${id}`, method: 'delete' })
}

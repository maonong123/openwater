import { request } from './request'

/**
 * OpenWater A10 对账备案（Step 6 T2；事实源=DeptAdminController @RequestMapping("/api/system/dept") 实码取证）：
 * - 已接：GET /system/dept/tree → List<DeptTreeVO>（R32：含停用部门，管理面需可见）
 * - 后端同域另有 POST/PUT /system/dept、DELETE /system/dept/{id}（部门管理页未建，Phase ③ 债务，暂不接）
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

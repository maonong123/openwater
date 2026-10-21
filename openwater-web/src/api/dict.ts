import { request } from './request'

/**
 * OpenWater A10 对账备案（Phase ③ T4；事实源=DictAdminController @RequestMapping("/api/system/dict") 实码取证）：
 * - 已接：GET    /system/dict/by-type/{type} → List<DictVO>（启用项随 status 一并出便于判别；
 *          唯一读端点，无全量列表——dict 页按类型查询：类型下拉预置 V2 种子两类型且可输可创）
 * - 已接：POST   /system/dict（body DictSaveRequest——新增，注意无 /save 子路径）
 * - 已接：PUT    /system/dict（body DictSaveRequest——更新，PUT 时 body.id 必填；(dict_type,value)
 *          应用层查重（R37）；字符串字段空串=未提供（hasText 口径，禁空串写 NOT NULL 列——M-3））
 * - 已接：DELETE /system/dict/{id}（逻辑删除）
 * - V2__seed 权限码（35xx 段逐字）：3500 字典管理 system:dict:list / 3511 字典新增
 *   system:dict:create / 3512 字典编辑 system:dict:update / 3513 字典删除 system:dict:delete
 * - V2__seed t_sys_dict 两类型（预置下拉）：enable_status（启用 '1'/停用 '0'）、
 *   menu_type（目录 '1'/菜单 '2'/按钮 '3'——与 R27 枚举 name 双表示共存，两通道不互转）
 */

/** 对齐后端 org.openwater.system.vo.DictVO（实体 Long 经 ToStringSerializer 序列化为 string） */
export interface DictVO {
  id: string
  dictType: string
  label: string
  value: string
  sort: number | null
  status: number | null
}

/** 对齐后端 org.openwater.system.dto.DictSaveRequest（dictType/label/value 必填；缺省 sort=0、status=1） */
export interface DictSaveRequest {
  id?: string | null
  dictType: string
  label: string
  value: string
  sort?: number | null
  status?: number | null
}

export function listDictByType(type: string) {
  return request<DictVO[]>({ url: `/system/dict/by-type/${type}`, method: 'get' })
}

export function createDict(data: DictSaveRequest) {
  return request({ url: '/system/dict', method: 'post', data })
}

export function updateDict(data: DictSaveRequest) {
  return request({ url: '/system/dict', method: 'put', data })
}

export function deleteDict(id: string | number) {
  return request({ url: `/system/dict/${id}`, method: 'delete' })
}

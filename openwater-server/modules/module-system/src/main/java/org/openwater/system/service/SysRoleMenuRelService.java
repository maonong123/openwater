package org.openwater.system.service;

import com.baomidou.mybatisplus.extension.service.IService;
import org.openwater.system.entity.SysRoleMenu;

/**
 * 角色-菜单关联的 MP 批量读写服务（saveBatch 承载体）。
 *
 * <p>plan §Task 7 / 控制者裁定 R30 要求「deleteByXxx + <b>saveBatch</b>」两步事务维护；
 * saveBatch 是 IService 上才有的批量 API（BaseMapper 无此方法），故按 MP 正典
 * ServiceImpl 模式为本关联表落地 IService 对。插两列 (role_id, menu_id) 均必填
 * （组合主键 NOT NULL，欠参由 service 层构造保证）。
 */
public interface SysRoleMenuRelService extends IService<SysRoleMenu> {
}

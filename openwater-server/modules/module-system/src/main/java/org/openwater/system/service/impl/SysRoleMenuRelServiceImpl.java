package org.openwater.system.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.openwater.system.entity.SysRoleMenu;
import org.openwater.system.mapper.SysRoleMenuMapper;
import org.openwater.system.service.SysRoleMenuRelService;
import org.springframework.stereotype.Service;

/**
 * {@link SysRoleMenuRelService} 实现：纯承载体，无业务方法（批量写走 saveBatch 契约）。
 */
@Service
public class SysRoleMenuRelServiceImpl extends ServiceImpl<SysRoleMenuMapper, SysRoleMenu>
        implements SysRoleMenuRelService {
}

package org.openwater.system.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 角色授权关联（t_sys_role_menu DDL 列投影，plan §Task 4 New 实体）。
 *
 * <p>复合主键 (role_id, menu_id)、DDL 无 id/create_time 等基列 → 平铺纯 POJO：
 * 不继承 {@link org.openwater.data.entity.MpBaseEntity}，也不加 @TableId（MP 原生不支持复合主键，
 * phase1b Task 4 控制者裁定 R1，同 {@link SysUserRole}）。
 */
@Data
@TableName("t_sys_role_menu")
public class SysRoleMenu implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 角色 ID（联合主键之一）
     */
    private Long roleId;

    /**
     * 菜单 ID（联合主键之一）
     */
    private Long menuId;
}

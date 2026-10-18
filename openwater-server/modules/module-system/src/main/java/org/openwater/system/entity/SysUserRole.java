package org.openwater.system.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 用户-角色关联（t_sys_user_role DDL 列投影；port 自 water-supply-platform/water-common）。
 *
 * <p>复合主键 (user_id, role_id)、DDL 无 id/create_time 等基列 → 平铺纯 POJO：
 * 不继承 {@link org.openwater.data.entity.MpBaseEntity}，也不加 @TableId（MP 原生不支持复合主键，
 * phase1b Task 4 控制者裁定 R1）。两列均 BIGINT，仅承载列投影，
 * 关联增删走 service/mapper 层 SQL（Task 5/16）。
 */
@Data
@TableName("t_sys_user_role")
public class SysUserRole implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 用户 ID（联合主键之一）
     */
    private Long userId;

    /**
     * 角色 ID（联合主键之一）
     */
    private Long roleId;
}

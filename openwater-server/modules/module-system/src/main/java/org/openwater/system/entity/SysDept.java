package org.openwater.system.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

/**
 * 部门（t_sys_dept DDL 列投影，plan §Task 4 New 实体。
 * 单组织 + 多部门模型：全部部门挂在母组织（parent_id=0 的根节点，见 V2 种子）下，
 * 本表是用户的 dept_id 挂靠目标（t_sys_user.dept_id NOT NULL）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_sys_dept")
public class SysDept extends MpBaseEntity {

    /**
     * 父部门 id（根节点为 0）
     */
    private Long parentId;

    private String name;

    private Integer sort;

    /**
     * 1=启用 0=停用
     */
    private Integer status;
}

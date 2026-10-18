package org.openwater.system.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

/**
 * 系统角色（t_sys_role DDL 列投影；port 自 water-supply-platform/water-common 的 SysRole）。
 *
 * <p>列取舍（DDL 为准）：旧 roleKey/roleName/description 对齐为本表 code/name/remark，
 * 并补 sort/status；旧代码平铺自持的 id/createTime/updateTime/deleted 改由
 * {@link MpBaseEntity} 承接（本表有 5 根基列，且旧实体缺 version 已补齐）。
 *
 * <p><b>唯一索引 × 逻辑删除交互口径</b>（同 SysUser.username，Task 11 评审要求；
 * 正式成文在 Task 16 service 层）：code 有 UNIQUE KEY uk_sys_role_code；status=0 为
 * 「停用≠删除」，软删后同 code 不再复用——新建同 code 角色会撞唯一索引而非复活旧行。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_sys_role")
public class SysRole extends MpBaseEntity {

    /**
     * 角色名
     */
    private String name;

    /**
     * 角色编码（UNIQUE，交互口径见类 javadoc）
     */
    private String code;

    private String remark;

    private Integer sort;

    /**
     * 1=启用 0=停用（停用≠删除，见类 javadoc）
     */
    private Integer status;
}

package org.openwater.system.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.time.LocalDateTime;

/**
 * 系统用户（t_sys_user DDL 列投影；port 自 water-supply-platform/water-common 的 SysUser）。
 *
 * <p>列取舍（plan 指示，DDL 为准）：删除 DDL 没有的 companyCode；旧 phone 对应本表列名
 * mobile（改名）；补充 deptId / lastLoginTime。基类 5 列由 {@link MpBaseEntity} 承接。
 *
 * <p><b>唯一索引 × 逻辑删除交互口径</b>（phase1b Task 11 评审要求实体层记录；
 * 正式成文在 Task 16 service 层）：username 有 UNIQUE KEY uk_sys_user_username；
 * status 是启停开关——「停用≠删除」，停用仅禁登录，行与唯一索引位均保留；
 * deleted 是软删位——同名用户被软删后行仍在、唯一索引仍被占用，新建同名用户会撞
 * uk_sys_user_username 而不复活旧行，即「软删后同名不再复用」。创建/启用等校验
 * 必须区分这两种语义，不能用 status=0 的行当作可回收账号。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_sys_user")
public class SysUser extends MpBaseEntity {

    /**
     * 挂部门（单组织+部门模型，t_sys_dept.id）
     */
    private Long deptId;

    /**
     * 登录名（UNIQUE，交互口径见类 javadoc）
     */
    private String username;

    /**
     * BCrypt 密文
     */
    private String password;

    private String nickname;

    private String mobile;

    private String email;

    /**
     * 1=启用 0=停用（停用≠删除，见类 javadoc）
     */
    private Integer status;

    /**
     * 最近登录时间（登录逻辑回写，Task 6）
     */
    private LocalDateTime lastLoginTime;
}

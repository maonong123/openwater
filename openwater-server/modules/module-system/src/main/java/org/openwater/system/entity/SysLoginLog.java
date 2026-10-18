package org.openwater.system.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 登录日志（t_sys_login_log DDL 列投影，plan §Task 4 New 实体）。
 *
 * <p>追加型日志表（表注释「追加型无逻辑删除」）：DDL 仅 id + 业务列 + create_time，
 * 无 update_time/deleted/version → 平铺独立实体，不继承 {@link org.openwater.data.entity.MpBaseEntity}
 * （plan §Task 4 例外条款 + phase1b Task 4 控制者裁定 R1）。
 * 仅写不改、永不软删：查询不得叠加 deleted=0 过滤也无从叠加。
 */
@Data
@TableName("t_sys_login_log")
public class SysLoginLog implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键（雪花 ID）
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 操作用户 id（登录失败时可能不存在，NULL 允许）
     */
    private Long userId;

    /**
     * 登录名（尝试登录时提交的用户名，必填）
     */
    private String username;

    private String ip;

    /**
     * 1=成功 0=失败（TINYINT NOT NULL 且无默认值：插入必须显式赋值）
     */
    private Integer success;

    /**
     * 结果描述（如失败原因）
     */
    private String message;

    /**
     * 登录时间（追加型：仅 create_time 有 fill，insert 时由 MyMetaObjectHandler 填充）
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}

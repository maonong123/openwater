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
 * 操作日志（t_sys_oper_log DDL 列投影，plan §Task 4 异常条款 New 实体）。
 *
 * <p>追加型日志表（表注释「追加型无逻辑删除」）：DDL 仅 id + 业务列 + create_time
 * （时间列只有 create_time 一列），无 update_time/deleted/version → 平铺独立实体，
 * 不继承 {@link org.openwater.data.entity.MpBaseEntity}（phase1b Task 4 控制者裁定 R1/R2）。
 * 只写不改，永不软删。
 */
@Data
@TableName("t_sys_oper_log")
public class SysOperLog implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键（雪花 ID）
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 操作用户 id（匿名操作允许 NULL）
     */
    private Long userId;

    /**
     * 操作用户名（允许 NULL）
     */
    private String username;

    /**
     * 业务模块（如 system:user）
     */
    private String module;

    /**
     * 操作动作（如 create / update / delete）
     */
    private String action;

    /**
     * 操作对象：资源 id 或参数摘要
     */
    private String target;

    private String ip;

    /**
     * 耗时毫秒（DDL 默认 0）
     */
    private Integer costMs;

    /**
     * 1=成功 0=失败（DDL 默认 1）
     */
    private Integer success;

    /**
     * 操作时间（追加型：仅 create_time 有 fill，insert 时由 MyMetaObjectHandler 填充）
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}

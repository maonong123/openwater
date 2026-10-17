package org.openwater.common.entity;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 基础实体：统一主键、创建/更新时间、逻辑删除、乐观锁
 *
 * <p>纯 POJO：MyBatis-Plus 注解（@TableId/@TableField/@Version 等）不在此处使用，
 * 由 starter-data 及业务实体层按需标注。
 *
 * <p>审计字段 createBy/updateBy（旧 BaseEntity 曾有）已随新 DDL 设计裁剪，
 * 新基准列仅 id/create_time/update_time/deleted/version。
 */
@Data
public class BaseEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键（雪花 ID）
     */
    private Long id;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;

    /**
     * 逻辑删除：0-未删除 1-已删除
     */
    private Integer deleted;

    /**
     * 乐观锁版本号（对齐新表 DDL；旧 BaseEntity 缺失此字段，本次补齐）
     */
    private Integer version;
}

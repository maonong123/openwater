package org.openwater.ops.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.time.LocalDateTime;

/**
 * 系统通知公告实体（业务列逐字平射旧 com.water.supply.entity.Notice；基列五件套继承 MpBaseEntity）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_notice")
public class Notice extends MpBaseEntity {

    /** 标题 */
    private String title;

    /** 内容 */
    private String content;

    /** 类型:0公告 1通知 */
    private Integer noticeType;

    /** 发布人 */
    private String publisher;
}

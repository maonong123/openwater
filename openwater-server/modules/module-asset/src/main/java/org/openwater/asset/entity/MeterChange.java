package org.openwater.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

/**
 * 表务流转记录（换表/维修/拆表留痕；port 自 water-supply-platform/water-data-center 的 MeterChange，基列为 D-A1 加法补齐）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_meter_change")
public class MeterChange extends MpBaseEntity {

    /** 动作：1换表 2维修 3拆表 */
    public static final int TYPE_REPLACE = 1;
    public static final int TYPE_REPAIR = 2;
    public static final int TYPE_REMOVE = 3;

    /** 原表号 */
    private String oldMeterNo;

    /** 新表号 */
    private String newMeterNo;

    /** 客户编号 */
    private String customerNo;

    /** 公司编码 */
    private String companyCode;

    /** 类型:1换表 2维修 3拆表 */
    private Integer changeType;

    /** 原因 */
    private String reason;

    /** 操作人（SecurityContext username，spec §1） */
    private String operator;
}

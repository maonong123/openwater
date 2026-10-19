package org.openwater.ops.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.time.LocalDateTime;

/**
 * 统一报警实体（业务列逐字平射旧 com.water.supply.entity.Alarm；基列五件套继承 MpBaseEntity；
 * 幂等业务键：uk_type_biz(alarm_type, biz_no)——scan 防重双保险见 AlarmServiceImpl）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_alarm")
public class Alarm extends MpBaseEntity {

    public static final String TYPE_METER_ANOMALY = "METER_ANOMALY";
    public static final String TYPE_BILL_OVERDUE = "BILL_OVERDUE";
    public static final String TYPE_RECONCILE_DIFF = "RECONCILE_DIFF";
    public static final String TYPE_IC_LOW_BALANCE = "IC_LOW_BALANCE";

    /** 级别: 一般 */
    public static final int LEVEL_INFO = 1;
    /** 级别: 重要 */
    public static final int LEVEL_WARN = 2;
    /** 级别: 紧急 */
    public static final int LEVEL_CRITICAL = 3;

    /** 类型:METER_ANOMALY/BILL_OVERDUE/RECONCILE_DIFF/IC_LOW_BALANCE */
    private String alarmType;

    /** 级别:1一般 2重要 3紧急 */
    private Integer level;

    /** 报警标题 */
    private String title;

    /** 报警内容 */
    private String content;

    /** 业务键（类型内去重） */
    private String bizNo;

    /** 所属公司编码 */
    private String companyCode;

    /** 状态:0未处理 1已处理 */
    private Integer status;

    /** 处理人 */
    private String handler;

    /** 处理人职位（非表字段，分页查询时联表填充） */
    @TableField(exist = false)
    private String handlerRole;

    /** 处理备注 */
    private String handleRemark;

    /** 处理时间 */
    private LocalDateTime handleTime;

    // 平铺 by 列：无自动填充（spec §6，t_alarm 原列，D-O4）
    private Long createBy;
    private Long updateBy;
}

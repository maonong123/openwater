package org.openwater.metering.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 抄表记录（t_meter_read_record 列投影；port 自 water-supply-platform/water-service-meter 的 MeterReadRecord）。
 * 幂等自然键：uk_meter_natural(customer_no, meter_no, read_time)——重放/并发兜底见 MeterReadServiceImpl。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_meter_read_record")
public class MeterReadRecord extends MpBaseEntity {

    /** 抄表状态：0待出账 1已出账 2异常（status=1 出账归 Step 3 billing，本模块仅写 0/2） */
    public static final int STATUS_PENDING = 0;
    public static final int STATUS_BILLED = 1;
    public static final int STATUS_ABNORMAL = 2;

    /** 抄表方式：manual 人工 / auto 自动 / ic IC卡（water-common 漂移副本缺此列，完整版在本实体） */
    public static final String READ_TYPE_MANUAL = "manual";
    public static final String READ_TYPE_AUTO = "auto";
    public static final String READ_TYPE_IC = "ic";

    /** 用户编号（幂等键成员） */
    private String customerNo;

    /** 用户名 */
    private String customerName;

    /** 所属供水公司编码 */
    private String companyCode;

    /** 表号（幂等键成员） */
    private String meterNo;

    /** 上次读数 */
    private BigDecimal lastRead;

    /** 本次读数 */
    private BigDecimal currentRead;

    /** 本期用量（submit/import 时由服务层算差写入） */
    private BigDecimal usageAmount;

    /** 抄表时间（幂等键成员） */
    private LocalDateTime readTime;

    /** 0待出账 1已出账 2异常 */
    private Integer status;

    /** manual人工 auto自动 ic卡 */
    private String readType;

    /** 无自动填充（spec §6.1，t_customer 先例） */
    private Long createBy;

    /** 无自动填充 */
    private Long updateBy;
}

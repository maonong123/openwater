package org.openwater.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.time.LocalDate;

/**
 * 水表档案实体（表务全生命周期；port 自 water-supply-platform/water-data-center 的 MeterInfo）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_meter_info")
public class MeterInfo extends MpBaseEntity {

    /** 表状态：0在用 1停用 2故障 3已拆除 4已报废 */
    public static final int ST_IN_USE = 0;
    public static final int ST_SUSPENDED = 1;
    public static final int ST_FAULT = 2;
    public static final int ST_REMOVED = 3;
    public static final int ST_SCRAPPED = 4;

    /** 表号（唯一） */
    private String meterNo;

    /** 型号 */
    private String meterModel;

    /** 厂商 */
    private String manufacturer;

    /** 口径（DN15/DN20/DN25...） */
    private String caliber;

    /** java.time.LocalDate；DB DATE */
    private LocalDate installDate;

    /** 安装位置 */
    private String installAddress;

    /** 所属客户编号 */
    private String customerNo;

    /** 所属供水公司 */
    private String companyCode;

    /** 状态:0在用 1停用 2故障 3已拆除 4已报废 */
    private Integer status;

    /** 备注 */
    private String remark;

    /** 无自动填充（spec §1 决策） */
    private Long createBy;

    /** 无自动填充 */
    private Long updateBy;
}

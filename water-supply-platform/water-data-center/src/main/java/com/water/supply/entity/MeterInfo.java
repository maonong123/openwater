package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 水表档案实体（表务全生命周期）
 */
@Data
@TableName("t_meter_info")
public class MeterInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final int ST_IN_USE = 0;
    public static final int ST_SUSPENDED = 1;
    public static final int ST_FAULT = 2;
    public static final int ST_REMOVED = 3;
    public static final int ST_SCRAPPED = 4;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 表号（唯一） */
    private String meterNo;

    /** 型号 */
    private String meterModel;

    /** 厂商 */
    private String manufacturer;

    /** 口径（DN15/DN20/DN25...） */
    private String caliber;

    /** 安装日期 */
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

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableField(fill = FieldFill.INSERT)
    private Long createBy;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updateBy;

    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}

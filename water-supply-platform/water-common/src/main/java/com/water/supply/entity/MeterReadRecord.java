package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("t_meter_read_record")
public class MeterReadRecord {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String customerNo;
    private String customerName;
    private String companyCode;
    private String meterNo;
    private BigDecimal lastRead;
    private BigDecimal currentRead;
    private BigDecimal usageAmount;
    private LocalDateTime readTime;
    private Integer status;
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
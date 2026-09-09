package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("t_bill")
public class Bill {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String billNo;
    private String customerNo;
    private String customerName;
    private String companyCode;
    private LocalDate billMonth;
    private BigDecimal usageAmount;
    private BigDecimal waterFee;
    private BigDecimal sewageFee;
    private BigDecimal extraFee;
    private BigDecimal totalAmount;
    private BigDecimal paidAmount;
    private Integer status;
    private LocalDateTime generateTime;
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
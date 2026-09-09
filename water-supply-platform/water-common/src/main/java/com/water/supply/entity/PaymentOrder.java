package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("t_payment_order")
public class PaymentOrder {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String paymentNo;
    private String billNo;
    private String customerNo;
    private String companyCode;
    private BigDecimal payAmount;
    private String payChannel;
    private Integer payStatus;
    private String tradeNo;
    private LocalDateTime payTime;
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
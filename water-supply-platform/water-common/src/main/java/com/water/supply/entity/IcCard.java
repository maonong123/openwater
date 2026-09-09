package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("t_ic_card")
public class IcCard {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String cardNo;
    private String customerNo;
    private String companyCode;
    private BigDecimal balance;
    private BigDecimal totalRecharge;
    private Integer status;
    private LocalDateTime lastRechargeTime;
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
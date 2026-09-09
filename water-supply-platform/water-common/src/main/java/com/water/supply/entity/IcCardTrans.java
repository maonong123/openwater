package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * IC卡资金流水实体
 */
@Data
@TableName("t_ic_card_trans")
public class IcCardTrans {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 卡号 */
    private String cardNo;

    /** 类型:recharge充值 consume扣费 */
    private String transType;

    /** 交易金额 */
    private BigDecimal amount;

    /** 变动前余额 */
    private BigDecimal balanceBefore;

    /** 变动后余额 */
    private BigDecimal balanceAfter;

    /** 操作人 */
    private String operatorName;

    /** 备注 */
    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT)
    private Integer deleted;
}

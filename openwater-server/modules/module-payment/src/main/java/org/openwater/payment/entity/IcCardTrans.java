package org.openwater.payment.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.math.BigDecimal;

/**
 * IC卡资金流水实体（业务列逐字平射旧 com.water.supply.entity.IcCardTrans；基列五件套继承 MpBaseEntity）。
 * D-P7：旧表无 update_time/create_by/update_by——补 update_time+version，不造 by 列。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_ic_card_trans")
public class IcCardTrans extends MpBaseEntity {

    /** 类型:recharge充值 */
    public static final String TYPE_RECHARGE = "recharge";
    /** 类型:consume扣费 */
    public static final String TYPE_CONSUME = "consume";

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
}

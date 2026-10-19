package org.openwater.payment.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * IC卡实体（业务列逐字平射旧 com.water.supply.entity.IcCard；基列五件套继承 MpBaseEntity）。
 * 资金一致性：余额原子更新+同事务流水（saveTrans），@RedisLock 防并发（D-P1）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_ic_card")
public class IcCard extends MpBaseEntity {

    /** 状态:0正常 */
    public static final int STATUS_NORMAL = 0;
    /** 状态:1挂失 */
    public static final int STATUS_LOST = 1;
    /** 状态:2注销 */
    public static final int STATUS_CANCELLED = 2;

    /** 卡号 */
    private String cardNo;

    /** 用户编号 */
    private String customerNo;

    /** 所属公司编码 */
    private String companyCode;

    /** 卡内余额 */
    private BigDecimal balance;

    /** 累计充值 */
    private BigDecimal totalRecharge;

    /** 状态:0正常 1挂失 2注销 */
    private Integer status;

    /** 最近充值时间 */
    private LocalDateTime lastRechargeTime;

    /** 平铺 by 列：无自动填充（spec §6，t_meter_read_record 同款） */
    private Long createBy;

    private Long updateBy;
}

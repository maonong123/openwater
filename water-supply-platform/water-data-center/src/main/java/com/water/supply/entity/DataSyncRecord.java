package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.water.supply.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 数据接入记录表（记录二级/三级供水公司上报的数据批次）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_data_sync_record")
public class DataSyncRecord extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /** 批次号 */
    private String batchNo;

    /** 来源公司编码 */
    private String companyCode;

    /** 公司层级: 2-二级, 3-三级 */
    private Integer companyLevel;

    /** 数据类型: meter-抄表, bill-账单, payment-支付, iccard-IC卡, company-公司档案 */
    private String dataType;

    /** 数据条数 */
    private Integer dataCount;

    /** 状态: 0-待处理 1-处理中 2-成功 3-失败 */
    private Integer status;

    /** 失败原因 */
    private String failReason;

    /** 接入开始时间 */
    private LocalDateTime syncStartTime;

    /** 接入完成时间 */
    private LocalDateTime syncEndTime;
}

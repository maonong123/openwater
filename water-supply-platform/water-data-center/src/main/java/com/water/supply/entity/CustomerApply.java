package com.water.supply.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 客户档案变更申请（过户/销户审批流）
 */
@Data
@TableName("t_customer_apply")
public class CustomerApply implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final int TYPE_TRANSFER = 1;
    public static final int TYPE_CLOSE = 2;

    public static final int ST_PENDING = 0;
    public static final int ST_APPROVED = 1;
    public static final int ST_REJECTED = 2;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 申请单号 */
    private String applyNo;

    /** 客户ID */
    private Long customerId;

    /** 客户编号 */
    private String customerNo;

    /** 类型:1过户 2销户 */
    private Integer applyType;

    /** 原户名 */
    private String oldOwner;

    /** 新户名（过户） */
    private String newOwner;

    /** 新联系电话（过户） */
    private String newPhone;

    /** 申请原因 */
    private String reason;

    /** 状态:0待审核 1已通过 2已驳回 */
    private Integer status;

    /** 申请人 */
    private String applicant;

    /** 审核人 */
    private String auditor;

    /** 审核意见 */
    private String auditRemark;

    /** 审核时间 */
    private LocalDateTime auditTime;

    private LocalDateTime createTime;

    private Integer deleted;
}

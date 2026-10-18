package org.openwater.asset.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.openwater.data.entity.MpBaseEntity;

import java.time.LocalDateTime;

/**
 * 客户档案变更申请（过户/销户审批流；port 自 water-supply-platform/water-data-center 的 CustomerApply，基列为 D-A1 加法补齐）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_customer_apply")
public class CustomerApply extends MpBaseEntity {

    /** 类型：1过户 2销户 */
    public static final int TYPE_TRANSFER = 1;
    public static final int TYPE_CLOSE = 2;

    /** 状态：0待审核 1已通过 2已驳回 */
    public static final int ST_PENDING = 0;
    public static final int ST_APPROVED = 1;
    public static final int ST_REJECTED = 2;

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
}

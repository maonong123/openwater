USE `water_platform`;

-- 客户档案变更申请（过户/销户审批流）
CREATE TABLE IF NOT EXISTS `t_customer_apply` (
    `id`          BIGINT       NOT NULL COMMENT '主键',
    `apply_no`    VARCHAR(32)  NOT NULL COMMENT '申请单号',
    `customer_id` BIGINT       NOT NULL COMMENT '客户ID',
    `customer_no` VARCHAR(32)  NOT NULL COMMENT '客户编号',
    `apply_type`  TINYINT      NOT NULL COMMENT '类型:1过户 2销户',
    `old_owner`   VARCHAR(64)  DEFAULT NULL COMMENT '原户名',
    `new_owner`   VARCHAR(64)  DEFAULT NULL COMMENT '新户名(过户)',
    `new_phone`   VARCHAR(20)  DEFAULT NULL COMMENT '新联系电话(过户)',
    `reason`      VARCHAR(255) DEFAULT NULL COMMENT '申请原因',
    `status`      TINYINT      DEFAULT 0 COMMENT '状态:0待审核 1已通过 2已驳回',
    `applicant`   VARCHAR(64)  DEFAULT NULL COMMENT '申请人',
    `auditor`     VARCHAR(64)  DEFAULT NULL COMMENT '审核人',
    `audit_remark` VARCHAR(255) DEFAULT NULL COMMENT '审核意见',
    `audit_time`  DATETIME     DEFAULT NULL COMMENT '审核时间',
    `create_time` DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `deleted`     TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_apply_no` (`apply_no`),
    KEY `idx_customer` (`customer_no`),
    KEY `idx_status` (`status`)
) ENGINE = InnoDB COMMENT ='客户档案变更申请';

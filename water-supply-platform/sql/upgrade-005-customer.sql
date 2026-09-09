USE `water_platform`;

-- 客户档案（用水户）——参照智慧水务营收系统标配设计
CREATE TABLE IF NOT EXISTS `t_customer` (
    `id`             BIGINT       NOT NULL COMMENT '主键',
    `customer_no`    VARCHAR(32)  NOT NULL COMMENT '客户编号',
    `customer_name`  VARCHAR(64)  NOT NULL COMMENT '户名',
    `phone`          VARCHAR(20)  DEFAULT NULL COMMENT '联系电话',
    `address`        VARCHAR(200) DEFAULT NULL COMMENT '用水地址',
    `customer_type`  TINYINT      DEFAULT 1 COMMENT '客户类型:1居民 2单位',
    `water_use_type` TINYINT      DEFAULT 1 COMMENT '用水性质:1居民生活 2非居民 3特种',
    `company_code`   VARCHAR(32)  DEFAULT NULL COMMENT '所属供水公司',
    `status`         TINYINT      DEFAULT 0 COMMENT '状态:0正常 1暂停 2销户',
    `remark`         VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `create_time`    DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `update_time`    DATETIME     DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
    `create_by`      BIGINT       DEFAULT NULL,
    `update_by`      BIGINT       DEFAULT NULL,
    `deleted`        TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_customer_no` (`customer_no`),
    KEY `idx_name` (`customer_name`),
    KEY `idx_company` (`company_code`)
) ENGINE = InnoDB COMMENT ='客户档案';

-- 存量抄表/账单数据中的客户自动建档（幂等）
INSERT IGNORE INTO `t_customer` (`id`, `customer_no`, `customer_name`, `company_code`, `customer_type`, `water_use_type`, `status`, `create_time`, `deleted`)
SELECT 80000000000000100 + ROW_NUMBER() OVER (ORDER BY u.customer_no),
       u.customer_no, MAX(u.customer_name), MAX(u.company_code), 1, 1, 0, NOW(), 0
FROM (
    SELECT customer_no, customer_name, company_code FROM `t_meter_read_record`
    WHERE deleted = 0 AND customer_no IS NOT NULL AND customer_no != ''
    UNION ALL
    SELECT customer_no, customer_name, company_code FROM `t_bill`
    WHERE deleted = 0 AND customer_no IS NOT NULL AND customer_no != ''
) u
GROUP BY u.customer_no;

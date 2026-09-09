USE `water_platform`;

-- 水表档案（表务全生命周期：入库→装表→(停用/故障)→拆除→报废）
CREATE TABLE IF NOT EXISTS `t_meter_info` (
    `id`              BIGINT       NOT NULL COMMENT '主键',
    `meter_no`        VARCHAR(64)  NOT NULL COMMENT '表号',
    `meter_model`     VARCHAR(64)  DEFAULT NULL COMMENT '型号',
    `manufacturer`    VARCHAR(64)  DEFAULT NULL COMMENT '厂商',
    `caliber`         VARCHAR(16)  DEFAULT NULL COMMENT '口径(DN15/DN20/DN25...)',
    `install_date`    DATE         DEFAULT NULL COMMENT '安装日期',
    `install_address` VARCHAR(200) DEFAULT NULL COMMENT '安装位置',
    `customer_no`     VARCHAR(32)  DEFAULT NULL COMMENT '所属客户编号',
    `company_code`    VARCHAR(32)  DEFAULT NULL COMMENT '所属供水公司',
    `status`          TINYINT      DEFAULT 0 COMMENT '状态:0在用 1停用 2故障 3已拆除 4已报废',
    `remark`          VARCHAR(255) DEFAULT NULL COMMENT '备注',
    `create_time`     DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `update_time`     DATETIME     DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
    `create_by`       BIGINT       DEFAULT NULL,
    `update_by`       BIGINT       DEFAULT NULL,
    `deleted`         TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_meter_no` (`meter_no`),
    KEY `idx_customer` (`customer_no`),
    KEY `idx_company` (`company_code`)
) ENGINE = InnoDB COMMENT ='水表档案';

-- 表务流转记录（换表/维修/拆表留痕）
CREATE TABLE IF NOT EXISTS `t_meter_change` (
    `id`           BIGINT       NOT NULL COMMENT '主键',
    `old_meter_no` VARCHAR(64)  DEFAULT NULL COMMENT '原表号',
    `new_meter_no` VARCHAR(64)  DEFAULT NULL COMMENT '新表号',
    `customer_no`  VARCHAR(32)  DEFAULT NULL COMMENT '客户编号',
    `company_code` VARCHAR(32)  DEFAULT NULL COMMENT '公司编码',
    `change_type`  TINYINT      NOT NULL COMMENT '类型:1换表 2维修 3拆表',
    `reason`       VARCHAR(255) DEFAULT NULL COMMENT '原因',
    `operator`     VARCHAR(64)  DEFAULT NULL COMMENT '经办人',
    `create_time`  DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `deleted`      TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_customer` (`customer_no`)
) ENGINE = InnoDB COMMENT ='表务流转记录';

-- 系统通知/公告
CREATE TABLE IF NOT EXISTS `t_notice` (
    `id`          BIGINT       NOT NULL COMMENT '主键',
    `title`       VARCHAR(128) NOT NULL COMMENT '标题',
    `content`     VARCHAR(1000) DEFAULT NULL COMMENT '内容',
    `notice_type` TINYINT      DEFAULT 0 COMMENT '类型:0公告 1通知',
    `publisher`   VARCHAR(64)  DEFAULT NULL COMMENT '发布人',
    `create_time` DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `deleted`     TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE = InnoDB COMMENT ='系统通知公告';

-- 存量抄表数据中的水表自动建档（幂等）
INSERT IGNORE INTO `t_meter_info` (`id`, `meter_no`, `customer_no`, `company_code`, `status`, `create_time`, `deleted`)
SELECT 70000000000000100 + ROW_NUMBER() OVER (ORDER BY meter_no), meter_no,
       SUBSTRING_INDEX(GROUP_CONCAT(customer_no ORDER BY create_time DESC), ',', 1),
       SUBSTRING_INDEX(GROUP_CONCAT(company_code ORDER BY create_time DESC), ',', 1),
       0, NOW(), 0
FROM `t_meter_read_record`
WHERE deleted = 0 AND meter_no IS NOT NULL AND meter_no != ''
GROUP BY meter_no;

-- 示例公告
INSERT IGNORE INTO `t_notice` (`id`, `title`, `content`, `notice_type`, `publisher`, `create_time`, `deleted`) VALUES
(70000000000000301, '平台上线通知', '水务数据资源整合平台已上线运行，请各公司及时核对客户档案与水表台账。', 0, 'admin', NOW(), 0),
(70000000000000302, '欠费催缴提醒', '请各公司营销人员每周核对欠费催缴列表，对逾期超过 60 天的用户开展电话催缴。', 1, 'admin', NOW(), 0);

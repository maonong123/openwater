USE `water_platform`;

-- 巡检任务（管网/表井/大表核查）
CREATE TABLE IF NOT EXISTS `t_inspection` (
    `id`               BIGINT       NOT NULL COMMENT '主键',
    `inspect_no`       VARCHAR(32)  NOT NULL COMMENT '巡检单号',
    `inspect_type`     TINYINT      DEFAULT 1 COMMENT '类型:1管网巡检 2表井巡检 3大表核查',
    `company_code`     VARCHAR(32)  DEFAULT NULL COMMENT '所属公司',
    `inspector`        VARCHAR(64)  DEFAULT NULL COMMENT '巡检人',
    `plan_date`        DATE         DEFAULT NULL COMMENT '计划日期',
    `address`          VARCHAR(200) DEFAULT NULL COMMENT '巡检区域/位置',
    `status`           TINYINT      DEFAULT 0 COMMENT '状态:0待巡检 1已完成 2异常上报',
    `result`           VARCHAR(255) DEFAULT NULL COMMENT '巡检结果',
    `abnormal_desc`    VARCHAR(512) DEFAULT NULL COMMENT '异常描述',
    `order_no`         VARCHAR(32)  DEFAULT NULL COMMENT '联动工单号(异常上报自动生成)',
    `finish_time`      DATETIME     DEFAULT NULL COMMENT '完成时间',
    `create_time`      DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `deleted`          TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inspect_no` (`inspect_no`),
    KEY `idx_status` (`status`),
    KEY `idx_plan_date` (`plan_date`)
) ENGINE = InnoDB COMMENT ='巡检任务';

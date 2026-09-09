USE `water_platform`;

-- 维修工单（报警联动派单→处置→闭环）
CREATE TABLE IF NOT EXISTS `t_repair_order` (
    `id`            BIGINT       NOT NULL COMMENT '主键',
    `order_no`      VARCHAR(32)  NOT NULL COMMENT '工单号',
    `alarm_id`      BIGINT       DEFAULT NULL COMMENT '来源报警ID(可空=手工创建)',
    `order_type`    TINYINT      DEFAULT 1 COMMENT '类型:1故障维修 2现场复核 3催缴协办',
    `title`         VARCHAR(128) NOT NULL COMMENT '标题',
    `description`   VARCHAR(512) DEFAULT NULL COMMENT '问题描述',
    `priority`      TINYINT      DEFAULT 1 COMMENT '优先级:1一般 2重要 3紧急',
    `status`        TINYINT      DEFAULT 0 COMMENT '状态:0待派单 1处理中 2已完成',
    `company_code`  VARCHAR(32)  DEFAULT NULL COMMENT '所属公司',
    `dispatcher`    VARCHAR(64)  DEFAULT NULL COMMENT '派单人',
    `handler`       VARCHAR(64)  DEFAULT NULL COMMENT '处理人',
    `result`        VARCHAR(512) DEFAULT NULL COMMENT '处理结果',
    `dispatch_time` DATETIME     DEFAULT NULL COMMENT '派单时间',
    `finish_time`   DATETIME     DEFAULT NULL COMMENT '完成时间',
    `create_time`   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `update_time`   DATETIME     DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
    `deleted`       TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_no` (`order_no`),
    KEY `idx_status` (`status`),
    KEY `idx_alarm` (`alarm_id`)
) ENGINE = InnoDB COMMENT ='维修工单';

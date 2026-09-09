USE `water_platform`;

-- 统一报警中心（参照智慧水务平台标配：分级报警 + 处理闭环）
CREATE TABLE IF NOT EXISTS `t_alarm` (
    `id`            BIGINT       NOT NULL COMMENT '主键',
    `alarm_type`    VARCHAR(32)  NOT NULL COMMENT '类型:METER_ANOMALY抄表异常/BILL_OVERDUE账单逾期/RECONCILE_DIFF对账差异/IC_LOW_BALANCE低余额',
    `level`         TINYINT      NOT NULL DEFAULT 1 COMMENT '级别:1一般 2重要 3紧急',
    `title`         VARCHAR(128) NOT NULL COMMENT '报警标题',
    `content`       VARCHAR(512) DEFAULT NULL COMMENT '报警内容',
    `biz_no`        VARCHAR(64)  NOT NULL COMMENT '业务键(类型内去重)',
    `company_code`  VARCHAR(32)  DEFAULT NULL COMMENT '所属公司编码',
    `status`        TINYINT      NOT NULL DEFAULT 0 COMMENT '状态:0未处理 1已处理',
    `handler`       VARCHAR(64)  DEFAULT NULL COMMENT '处理人',
    `handle_remark` VARCHAR(255) DEFAULT NULL COMMENT '处理备注',
    `handle_time`   DATETIME     DEFAULT NULL COMMENT '处理时间',
    `create_time`   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `update_time`   DATETIME     DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
    `create_by`     BIGINT       DEFAULT NULL,
    `update_by`     BIGINT       DEFAULT NULL,
    `deleted`       TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_type_biz` (`alarm_type`, `biz_no`),
    KEY `idx_status` (`status`),
    KEY `idx_create_time` (`create_time`)
) ENGINE = InnoDB COMMENT ='统一报警中心';

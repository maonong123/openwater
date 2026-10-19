-- =============================================================
-- V12: 运营四表 DDL（module-ops）
-- 业务列逐字转录自 water-supply-platform/sql/upgrade-004-alarm.sql（t_alarm）、
--   upgrade-007-workorder.sql（t_repair_order）、upgrade-009-inspection.sql（t_inspection）、
--   upgrade-006-meter-info.sql L44~（t_notice）
-- 五件套归一（D-O4）：四表补 version INT；t_repair_order/t_inspection/t_notice 旧缺 update_time → 补齐；
--   t_alarm 保留旧 create_by/update_by（平铺无自动填充）；后三表旧无 by 列不造列
-- id 策略：DDL 声明 AUTO_INCREMENT，实体 ASSIGN_ID 显式雪花携 id（自增休眠，V4 同款声明）
-- uk_type_biz / uk_order_no / uk_inspect_no 旧名逐字保留；普通索引按规约前缀化 idx_al_/idx_wo_/idx_in_/idx_no_
-- 本文件只写，由 Flyway 启动 apply
-- =============================================================
DROP TABLE IF EXISTS `t_alarm`;
CREATE TABLE `t_alarm` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `alarm_type`    VARCHAR(32)  NOT NULL COMMENT '类型:METER_ANOMALY/BILL_OVERDUE/RECONCILE_DIFF/IC_LOW_BALANCE',
    `level`         TINYINT      NOT NULL DEFAULT 1 COMMENT '级别:1一般 2重要 3紧急',
    `title`         VARCHAR(128) NOT NULL COMMENT '报警标题',
    `content`       VARCHAR(512) DEFAULT NULL COMMENT '报警内容',
    `biz_no`        VARCHAR(64)  NOT NULL COMMENT '业务键(类型内去重)',
    `company_code`  VARCHAR(32)  DEFAULT NULL COMMENT '所属公司编码',
    `status`        TINYINT      NOT NULL DEFAULT 0 COMMENT '状态:0未处理 1已处理',
    `handler`       VARCHAR(64)  DEFAULT NULL COMMENT '处理人',
    `handle_remark` VARCHAR(255) DEFAULT NULL COMMENT '处理备注',
    `handle_time`   DATETIME     DEFAULT NULL COMMENT '处理时间',
    -- 统一基列
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`     BIGINT       DEFAULT NULL,
    `update_by`     BIGINT       DEFAULT NULL,
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_type_biz` (`alarm_type`, `biz_no`),
    KEY `idx_al_status` (`status`),
    KEY `idx_al_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='统一报警';

DROP TABLE IF EXISTS `t_repair_order`;
CREATE TABLE `t_repair_order` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `order_no`      VARCHAR(32)  NOT NULL COMMENT '工单号',
    `alarm_id`      BIGINT       DEFAULT NULL COMMENT '来源报警ID(可空=手工创建)',
    `order_type`    TINYINT      DEFAULT 1 COMMENT '类型:1故障维修 2现场复核 3催缴协办',
    `title`         VARCHAR(128) NOT NULL COMMENT '工单标题',
    `description`   VARCHAR(512) DEFAULT NULL COMMENT '问题描述',
    `priority`      TINYINT      DEFAULT 1 COMMENT '优先级:1一般 2重要 3紧急',
    `status`        TINYINT      DEFAULT 0 COMMENT '状态:0待派单 1处理中 2已完成',
    `company_code`  VARCHAR(32)  DEFAULT NULL COMMENT '所属公司编码',
    `dispatcher`    VARCHAR(64)  DEFAULT NULL COMMENT '派单人',
    `handler`       VARCHAR(64)  DEFAULT NULL COMMENT '处理人',
    `result`        VARCHAR(512) DEFAULT NULL COMMENT '处理结果',
    `dispatch_time` DATETIME     DEFAULT NULL COMMENT '派单时间',
    `finish_time`   DATETIME     DEFAULT NULL COMMENT '完成时间',
    -- 统一基列
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_no` (`order_no`),
    KEY `idx_wo_status` (`status`),
    KEY `idx_wo_alarm` (`alarm_id`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='维修工单';

DROP TABLE IF EXISTS `t_inspection`;
CREATE TABLE `t_inspection` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `inspect_no`    VARCHAR(32)  NOT NULL COMMENT '巡检单号',
    `inspect_type`  TINYINT      DEFAULT 1 COMMENT '类型:1管网巡检 2表井巡检 3大表核查',
    `company_code`  VARCHAR(32)  DEFAULT NULL COMMENT '所属公司编码',
    `inspector`     VARCHAR(64)  DEFAULT NULL COMMENT '巡检人',
    `plan_date`     DATE         DEFAULT NULL COMMENT '计划日期',
    `address`       VARCHAR(200) DEFAULT NULL COMMENT '巡检区域/位置',
    `status`        TINYINT      DEFAULT 0 COMMENT '状态:0待巡检 1已完成 2异常上报',
    `result`        VARCHAR(255) DEFAULT NULL COMMENT '巡检结果',
    `abnormal_desc` VARCHAR(512) DEFAULT NULL COMMENT '异常描述',
    `order_no`      VARCHAR(32)  DEFAULT NULL COMMENT '联动工单号(异常上报自动生成)',
    `finish_time`   DATETIME     DEFAULT NULL COMMENT '完成时间',
    -- 统一基列
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_inspect_no` (`inspect_no`),
    KEY `idx_in_status` (`status`),
    KEY `idx_in_plan_date` (`plan_date`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='巡检任务';

DROP TABLE IF EXISTS `t_notice`;
CREATE TABLE `t_notice` (
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `title`        VARCHAR(128) NOT NULL COMMENT '标题',
    `content`      VARCHAR(1000) DEFAULT NULL COMMENT '内容',
    `notice_type`  TINYINT      DEFAULT 0 COMMENT '类型:0公告 1通知',
    `publisher`    VARCHAR(64)  DEFAULT NULL COMMENT '发布人',
    -- 统一基列
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `deleted`      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`      INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    KEY `idx_no_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='通知公告';

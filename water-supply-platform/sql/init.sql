-- =============================================================
-- 水务数据资源整合平台 - MySQL 8.x 初始化脚本
-- 数据库: water_platform
-- 说明: 覆盖 公司档案/数据接入记录/抄表/对账/支付/IC卡/账单 核心表
-- =============================================================

CREATE DATABASE IF NOT EXISTS `water_platform`
    DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

USE `water_platform`;

-- 供水公司档案（1-总公司, 2-二级, 3-三级）
DROP TABLE IF EXISTS `t_water_company`;
CREATE TABLE `t_water_company` (
    `id`            BIGINT       NOT NULL COMMENT '主键',
    `company_code`  VARCHAR(64)  NOT NULL COMMENT '公司编码',
    `company_name`  VARCHAR(128) NOT NULL COMMENT '公司名称',
    `company_level` TINYINT      NOT NULL COMMENT '层级:1总公司 2二级 3三级',
    `parent_code`   VARCHAR(64)  DEFAULT NULL COMMENT '上级公司编码',
    `province`      VARCHAR(64)  DEFAULT NULL COMMENT '省',
    `city`          VARCHAR(64)  DEFAULT NULL COMMENT '市',
    `manager`       VARCHAR(64)  DEFAULT NULL COMMENT '负责人',
    `phone`         VARCHAR(32)  DEFAULT NULL COMMENT '联系电话',
    `status`        TINYINT      DEFAULT 1 COMMENT '状态:0停用 1启用',
    `create_time`   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `update_time`   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `create_by`     BIGINT       DEFAULT NULL,
    `update_by`     BIGINT       DEFAULT NULL,
    `deleted`       TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_company_code` (`company_code`),
    KEY `idx_level` (`company_level`)
) ENGINE = InnoDB COMMENT ='供水公司档案';

-- 数据接入记录
DROP TABLE IF EXISTS `t_data_sync_record`;
CREATE TABLE `t_data_sync_record` (
    `id`              BIGINT      NOT NULL COMMENT '主键',
    `batch_no`        VARCHAR(64) NOT NULL COMMENT '批次号',
    `company_code`    VARCHAR(64) NOT NULL COMMENT '来源公司编码',
    `company_level`   TINYINT     DEFAULT NULL COMMENT '公司层级:2二级 3三级',
    `data_type`       VARCHAR(32) NOT NULL COMMENT '数据类型:meter抄表 bill账单 payment支付 iccard卡 company公司',
    `data_count`      INT         DEFAULT 0 COMMENT '数据条数',
    `status`          TINYINT     DEFAULT 0 COMMENT '状态:0待处理 1处理中 2成功 3失败',
    `fail_reason`     VARCHAR(512) DEFAULT NULL COMMENT '失败原因',
    `sync_start_time` DATETIME    DEFAULT NULL COMMENT '接入开始时间',
    `sync_end_time`   DATETIME    DEFAULT NULL COMMENT '接入完成时间',
    `create_time`     DATETIME    DEFAULT CURRENT_TIMESTAMP,
    `update_time`     DATETIME    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `create_by`       BIGINT      DEFAULT NULL,
    `update_by`       BIGINT      DEFAULT NULL,
    `deleted`         TINYINT     DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_batch_no` (`batch_no`),
    KEY `idx_company_code` (`company_code`),
    KEY `idx_data_type` (`data_type`)
) ENGINE = InnoDB COMMENT ='数据接入记录';

-- 协议字段映射
DROP TABLE IF EXISTS `t_field_mapping`;
CREATE TABLE `t_field_mapping` (
    `id`            BIGINT       NOT NULL COMMENT '主键',
    `protocol`      VARCHAR(32)  NOT NULL COMMENT '协议:http-json/csv',
    `data_type`     VARCHAR(32)  NOT NULL COMMENT '数据类型:meter/bill/payment/iccard/company',
    `source_field`  VARCHAR(128) NOT NULL COMMENT '源字段',
    `target_field`  VARCHAR(128) NOT NULL COMMENT '目标字段',
    `transform`     VARCHAR(16)  NOT NULL DEFAULT 'none' COMMENT '转换:none/trim/upper/lower/number',
    `enabled`       TINYINT      NOT NULL DEFAULT 1 COMMENT '是否启用:0否 1是',
    `version`       INT          NOT NULL DEFAULT 1 COMMENT '版本号',
    `create_time`   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `update_time`   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted`       TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_field_mapping` (`protocol`,`data_type`,`source_field`,`version`)
) ENGINE = InnoDB COMMENT ='协议字段映射';

-- 数据链路血缘
DROP TABLE IF EXISTS `t_data_lineage`;
CREATE TABLE `t_data_lineage` (
    `id`             BIGINT       NOT NULL COMMENT '主键',
    `batch_no`       VARCHAR(64)  NOT NULL COMMENT '批次号',
    `company_code`   VARCHAR(64)  DEFAULT NULL COMMENT '来源公司编码',
    `data_type`      VARCHAR(32)  DEFAULT NULL COMMENT '数据类型',
    `protocol`       VARCHAR(32)  DEFAULT NULL COMMENT '协议',
    `sync_record_id` BIGINT       DEFAULT NULL COMMENT '接入记录ID',
    `target_entity`  VARCHAR(64)  DEFAULT NULL COMMENT '目标业务实体',
    `target_biz_no`  VARCHAR(128) DEFAULT NULL COMMENT '目标业务单号',
    `status`         TINYINT      NOT NULL DEFAULT 0 COMMENT '状态:0成功 1失败',
    `fail_reason`    VARCHAR(512) DEFAULT NULL COMMENT '失败原因',
    `node_no`        INT          NOT NULL COMMENT '环节:1接入 2适配 3映射 4分发',
    `create_time`    DATETIME     DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_lineage_batch` (`batch_no`),
    KEY `idx_lineage_sync` (`sync_record_id`)
) ENGINE = InnoDB COMMENT ='数据链路血缘';

-- 抄表记录
DROP TABLE IF EXISTS `t_meter_read_record`;
CREATE TABLE `t_meter_read_record` (
    `id`            BIGINT       NOT NULL COMMENT '主键',
    `customer_no`   VARCHAR(64)  NOT NULL COMMENT '用户编号',
    `customer_name` VARCHAR(64)  DEFAULT NULL COMMENT '用户名',
    `company_code`  VARCHAR(64)  NOT NULL COMMENT '所属公司编码',
    `meter_no`      VARCHAR(64)  NOT NULL COMMENT '表号',
    `last_read`     DECIMAL(12,2) DEFAULT 0 COMMENT '上次读数',
    `current_read`  DECIMAL(12,2) DEFAULT 0 COMMENT '本次读数',
    `usage_amount`  DECIMAL(12,2) DEFAULT 0 COMMENT '本期用量',
    `read_time`     DATETIME     DEFAULT NULL COMMENT '抄表时间',
    `status`        TINYINT      DEFAULT 0 COMMENT '状态:0待出账 1已出账 2异常',
    `read_type`     VARCHAR(16)  DEFAULT 'manual' COMMENT '方式:manual人工 auto自动 ic卡',
    `create_time`   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `update_time`   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `create_by`     BIGINT       DEFAULT NULL,
    `update_by`     BIGINT       DEFAULT NULL,
    `deleted`       TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_customer_no` (`customer_no`),
    KEY `idx_company_code` (`company_code`),
    KEY `idx_meter_no` (`meter_no`),
    UNIQUE KEY `uk_meter_natural` (`customer_no`, `meter_no`, `read_time`)
) ENGINE = InnoDB COMMENT ='抄表记录';

-- 账单
DROP TABLE IF EXISTS `t_bill`;
CREATE TABLE `t_bill` (
    `id`            BIGINT       NOT NULL COMMENT '主键',
    `bill_no`       VARCHAR(64)  NOT NULL COMMENT '账单号',
    `customer_no`   VARCHAR(64)  NOT NULL COMMENT '用户编号',
    `customer_name` VARCHAR(64)  DEFAULT NULL COMMENT '用户名',
    `company_code`  VARCHAR(64)  NOT NULL COMMENT '所属公司编码',
    `bill_month`    DATE         DEFAULT NULL COMMENT '账单月份',
    `usage_amount`  DECIMAL(12,2) DEFAULT 0 COMMENT '用水量',
    `water_fee`     DECIMAL(12,2) DEFAULT 0 COMMENT '水费',
    `sewage_fee`    DECIMAL(12,2) DEFAULT 0 COMMENT '污水处理费',
    `extra_fee`     DECIMAL(12,2) DEFAULT 0 COMMENT '附加费',
    `total_amount`  DECIMAL(12,2) DEFAULT 0 COMMENT '应收金额',
    `paid_amount`   DECIMAL(12,2) DEFAULT 0 COMMENT '已收金额',
    `status`        TINYINT      DEFAULT 0 COMMENT '状态:0未缴 1已缴 2逾期 3作废',
    `generate_time` DATETIME     DEFAULT NULL COMMENT '出账时间',
    `create_time`   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `update_time`   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `create_by`     BIGINT       DEFAULT NULL,
    `update_by`     BIGINT       DEFAULT NULL,
    `deleted`       TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_bill_no` (`bill_no`),
    KEY `idx_customer_no` (`customer_no`),
    KEY `idx_company_code` (`company_code`),
    KEY `idx_status` (`status`),
    UNIQUE KEY `uk_bill_natural` (`customer_no`, `bill_month`)
) ENGINE = InnoDB COMMENT ='账单';

-- 支付单
DROP TABLE IF EXISTS `t_payment_order`;
CREATE TABLE `t_payment_order` (
    `id`            BIGINT        NOT NULL COMMENT '主键',
    `payment_no`    VARCHAR(64)   NOT NULL COMMENT '支付单号',
    `bill_no`       VARCHAR(64)   DEFAULT NULL COMMENT '账单号',
    `customer_no`   VARCHAR(64)   NOT NULL COMMENT '用户编号',
    `company_code`  VARCHAR(64)   NOT NULL COMMENT '所属公司编码',
    `pay_amount`    DECIMAL(12,2) NOT NULL COMMENT '支付金额',
    `pay_channel`   VARCHAR(16)   DEFAULT NULL COMMENT '方式:wechat微信 alipay支付宝 bank银行代扣 ic卡 counter柜台',
    `pay_status`    TINYINT       DEFAULT 0 COMMENT '状态:0创建 1支付中 2成功 3失败 4退款',
    `trade_no`      VARCHAR(64)   DEFAULT NULL COMMENT '第三方交易号',
    `pay_time`      DATETIME      DEFAULT NULL COMMENT '支付时间',
    `create_time`   DATETIME      DEFAULT CURRENT_TIMESTAMP,
    `update_time`   DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `create_by`     BIGINT        DEFAULT NULL,
    `update_by`     BIGINT        DEFAULT NULL,
    `deleted`       TINYINT       DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payment_no` (`payment_no`),
    KEY `idx_bill_no` (`bill_no`),
    KEY `idx_customer_no` (`customer_no`),
    KEY `idx_company_code` (`company_code`)
) ENGINE = InnoDB COMMENT ='支付单';

-- IC卡
DROP TABLE IF EXISTS `t_ic_card`;
CREATE TABLE `t_ic_card` (
    `id`                BIGINT        NOT NULL COMMENT '主键',
    `card_no`           VARCHAR(64)   NOT NULL COMMENT '卡号',
    `customer_no`       VARCHAR(64)   NOT NULL COMMENT '用户编号',
    `company_code`      VARCHAR(64)   NOT NULL COMMENT '所属公司编码',
    `balance`           DECIMAL(12,2) DEFAULT 0 COMMENT '卡内余额',
    `total_recharge`    DECIMAL(12,2) DEFAULT 0 COMMENT '累计充值',
    `status`            TINYINT       DEFAULT 0 COMMENT '状态:0正常 1挂失 2注销',
    `last_recharge_time` DATETIME     DEFAULT NULL COMMENT '最近充值时间',
    `create_time`       DATETIME      DEFAULT CURRENT_TIMESTAMP,
    `update_time`       DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `create_by`         BIGINT        DEFAULT NULL,
    `update_by`         BIGINT        DEFAULT NULL,
    `deleted`           TINYINT       DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_card_no` (`card_no`),
    KEY `idx_customer_no` (`customer_no`),
    KEY `idx_company_code` (`company_code`)
) ENGINE = InnoDB COMMENT ='IC卡';

-- 对账记录
DROP TABLE IF EXISTS `t_reconcile_record`;
CREATE TABLE `t_reconcile_record` (
    `id`             BIGINT        NOT NULL COMMENT '主键',
    `batch_no`       VARCHAR(64)   DEFAULT NULL COMMENT '对账批次号',
    `bill_no`        VARCHAR(64)   DEFAULT NULL COMMENT '账单号',
    `payment_no`     VARCHAR(64)   DEFAULT NULL COMMENT '支付单号',
    `customer_no`    VARCHAR(64)   NOT NULL COMMENT '用户编号',
    `company_code`   VARCHAR(64)   NOT NULL COMMENT '所属公司编码',
    `bill_amount`    DECIMAL(12,2) DEFAULT 0 COMMENT '应付金额',
    `paid_amount`    DECIMAL(12,2) DEFAULT 0 COMMENT '实付金额',
    `diff_amount`    DECIMAL(12,2) DEFAULT 0 COMMENT '差额',
    `status`         TINYINT       DEFAULT 0 COMMENT '结果:0待对账 1一致 2不一致',
    `reconcile_time` DATETIME      DEFAULT NULL COMMENT '对账时间',
    `remark`         VARCHAR(512)  DEFAULT NULL COMMENT '差异说明',
    `create_time`    DATETIME      DEFAULT CURRENT_TIMESTAMP,
    `update_time`    DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `create_by`      BIGINT        DEFAULT NULL,
    `update_by`      BIGINT        DEFAULT NULL,
    `deleted`        TINYINT       DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_batch_no` (`batch_no`),
    KEY `idx_customer_no` (`customer_no`),
    KEY `idx_company_code` (`company_code`),
    KEY `idx_status` (`status`)
) ENGINE = InnoDB COMMENT ='对账记录';

-- 示例：登记一家总公司和两家二级公司
INSERT INTO `t_water_company`
(`id`, `company_code`, `company_name`, `company_level`, `parent_code`, `province`, `city`, `manager`, `phone`, `status`)
VALUES
(1, 'HQ001', '某市水务集团总公司', 1, NULL, '浙江省', '杭州市', '张三', '0571-88888888', 1),
(2, 'SEC001', '城东二级供水公司', 2, 'HQ001', '浙江省', '杭州市', '李四', '0571-66666666', 1),
(3, 'SEC002', '城西二级供水公司', 2, 'HQ001', '浙江省', '杭州市', '王五', '0571-55555555', 1);

-- =============================================================
-- 系统管理模块 - 用户 / 角色 / 操作日志
-- =============================================================

-- 系统用户
DROP TABLE IF EXISTS `t_sys_user`;
CREATE TABLE `t_sys_user` (
    `id`            BIGINT       NOT NULL COMMENT '主键',
    `username`      VARCHAR(64)  NOT NULL COMMENT '用户名',
    `password`      VARCHAR(128) NOT NULL COMMENT 'BCrypt 加密密码',
    `nickname`      VARCHAR(64)  DEFAULT NULL COMMENT '昵称',
    `phone`         VARCHAR(32)  DEFAULT NULL COMMENT '手机号',
    `email`         VARCHAR(128) DEFAULT NULL COMMENT '邮箱',
    `company_code`  VARCHAR(64)  DEFAULT NULL COMMENT '所属供水公司编码',
    `status`        TINYINT      DEFAULT 1 COMMENT '状态:0停用 1启用',
    `last_login_time` DATETIME    DEFAULT NULL COMMENT '最近登录时间',
    `create_time`   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `update_time`   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `create_by`     BIGINT       DEFAULT NULL,
    `update_by`     BIGINT       DEFAULT NULL,
    `deleted`       TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    KEY `idx_company_code` (`company_code`)
) ENGINE = InnoDB COMMENT ='系统用户';

-- 系统角色
DROP TABLE IF EXISTS `t_sys_role`;
CREATE TABLE `t_sys_role` (
    `id`            BIGINT       NOT NULL COMMENT '主键',
    `role_key`      VARCHAR(32)  NOT NULL COMMENT '角色标识:admin/manager/operator/paymanager',
    `role_name`     VARCHAR(64)  NOT NULL COMMENT '角色名称',
    `description`   VARCHAR(256) DEFAULT NULL COMMENT '角色描述',
    `status`        TINYINT      DEFAULT 1 COMMENT '状态:0停用 1启用',
    `create_time`   DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `update_time`   DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted`       TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_role_key` (`role_key`)
) ENGINE = InnoDB COMMENT ='系统角色';

-- 用户角色关联
DROP TABLE IF EXISTS `t_sys_user_role`;
CREATE TABLE `t_sys_user_role` (
    `id`         BIGINT   NOT NULL COMMENT '主键',
    `user_id`    BIGINT   NOT NULL COMMENT '用户ID',
    `role_id`    BIGINT   NOT NULL COMMENT '角色ID',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
    `deleted`    TINYINT  DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_role` (`user_id`, `role_id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_role_id` (`role_id`)
) ENGINE = InnoDB COMMENT ='用户角色关联';

-- 操作日志
DROP TABLE IF EXISTS `t_sys_log`;
CREATE TABLE `t_sys_log` (
    `id`              BIGINT       NOT NULL COMMENT '主键',
    `module`          VARCHAR(64)  DEFAULT NULL COMMENT '操作模块',
    `operation`       VARCHAR(128) DEFAULT NULL COMMENT '操作描述',
    `method`          VARCHAR(255) DEFAULT NULL COMMENT '调用的方法',
    `request_method`  VARCHAR(16)  DEFAULT NULL COMMENT 'HTTP 方法',
    `request_url`     VARCHAR(512) DEFAULT NULL COMMENT '请求 URL',
    `request_params`  TEXT         DEFAULT NULL COMMENT '请求参数',
    `response_data`   TEXT         DEFAULT NULL COMMENT '响应结果',
    `operator_id`     BIGINT       DEFAULT NULL COMMENT '操作人ID',
    `operator_name`   VARCHAR(64)  DEFAULT NULL COMMENT '操作人姓名',
    `ip`              VARCHAR(64)  DEFAULT NULL COMMENT '客户端 IP',
    `cost_time`       BIGINT       DEFAULT NULL COMMENT '耗时(ms)',
    `status`          TINYINT      DEFAULT 1 COMMENT '状态:1成功 0失败',
    `error_msg`       TEXT         DEFAULT NULL COMMENT '错误信息',
    `create_time`     DATETIME     DEFAULT CURRENT_TIMESTAMP,
    `deleted`         TINYINT      DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_operator_id` (`operator_id`),
    KEY `idx_create_time` (`create_time`),
    KEY `idx_module` (`module`)
) ENGINE = InnoDB COMMENT ='系统操作日志';

-- 种子数据：角色（INSERT IGNORE 保证脚本可重复执行）
INSERT IGNORE INTO `t_sys_role` (`id`, `role_key`, `role_name`, `description`) VALUES
(1, 'admin', '超级管理员', '系统超级管理员，拥有所有权限'),
(2, 'manager', '供水公司管理员', '管辖范围内供水公司的管理员'),
(3, 'operator', '操作员', '日常业务操作人员'),
(4, 'paymanager', '支付管理员', '可执行支付成功/退款操作');

-- 种子数据：用户（密码 admin123 / op123 均使用 BCrypt 加密）
-- admin123 -> $2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy
-- op123    -> $2a$10$7JB720yubVSZvUI0E2MQX.PdjfFzjHm9LzE3wQDxKwCJN3jOu7sYW
INSERT IGNORE INTO `t_sys_user` (`id`, `username`, `password`, `nickname`, `phone`, `status`) VALUES
(1, 'admin', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', '超级管理员', '13800000000', 1),
(2, 'operator', '$2a$10$7JB720yubVSZvUI0E2MQX.PdjfFzjHm9LzE3wQDxKwCJN3jOu7sYW', '操作员', '13800000001', 1);

INSERT IGNORE INTO `t_sys_user_role` (`id`, `user_id`, `role_id`) VALUES
(1, 1, 1),
(2, 2, 3),
(3, 2, 4);

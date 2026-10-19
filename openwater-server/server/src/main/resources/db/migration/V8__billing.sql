-- =============================================================
-- V8: 账单表（module-billing）
-- 业务列逐字转录自 water-supply-platform/sql/init.sql L125~151（t_bill）
-- 基列五件套归一（D-M7 同款）：t_bill 保留旧 create_by/update_by（平铺无自动填充）、
--   补 version INT 归一 MpBaseEntity 五件套
-- id 策略：DDL 声明 AUTO_INCREMENT，实体 ASSIGN_ID 显式雪花携 id（自增休眠，V4 同款声明）
-- uk_bill_no / uk_bill_natural 旧名逐字保留；普通索引按规约前缀化 idx_bill_*
-- 本文件只写，由 Flyway 启动 apply
-- =============================================================
DROP TABLE IF EXISTS `t_bill`;
CREATE TABLE `t_bill` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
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
    -- 统一基列
    `create_time`   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`     BIGINT       DEFAULT NULL,
    `update_by`     BIGINT       DEFAULT NULL,
    `deleted`       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_bill_no` (`bill_no`),
    UNIQUE KEY `uk_bill_natural` (`customer_no`, `bill_month`),
    KEY `idx_bill_customer_no` (`customer_no`),
    KEY `idx_bill_company_code` (`company_code`),
    KEY `idx_bill_status` (`status`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='账单';

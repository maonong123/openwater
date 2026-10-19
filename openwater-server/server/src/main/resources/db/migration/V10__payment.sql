-- =============================================================
-- V10: 收费支付四表（module-payment）
-- 业务列逐字转录自 water-supply-platform/sql/init.sql L155~198（t_payment_order/t_ic_card）、
--   L201~225（t_reconcile_record）、upgrade-003-iccard-trans.sql（t_ic_card_trans）
-- 基列五件套归一（D-P7）：三表保留旧 create_by/update_by（平铺无自动填充）、t_ic_card_trans 旧无
--   update_time/by——补 update_time+version 不造 by；四表补 version INT 归一 MpBaseEntity 五件套
-- id 策略：DDL 声明 AUTO_INCREMENT，实体 ASSIGN_ID 显式雪花携 id（自增休眠，V4 同款声明）
-- uk_payment_no/uk_card_no 旧名逐字保留；普通索引按规约前缀化 idx_pay_/idx_ic_/idx_ict_/idx_rc_
-- 本文件只写，由 Flyway 启动 apply
-- =============================================================

DROP TABLE IF EXISTS `t_payment_order`;
CREATE TABLE `t_payment_order` (
    `id`            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `payment_no`    VARCHAR(64)   NOT NULL COMMENT '支付单号',
    `bill_no`       VARCHAR(64)   DEFAULT NULL COMMENT '账单号',
    `customer_no`   VARCHAR(64)   NOT NULL COMMENT '用户编号',
    `company_code`  VARCHAR(64)   NOT NULL COMMENT '所属公司编码',
    `pay_amount`    DECIMAL(12,2) NOT NULL COMMENT '支付金额',
    `pay_channel`   VARCHAR(16)   DEFAULT NULL COMMENT '方式:wechat微信 alipay支付宝 bank银行代扣 ic卡 counter柜台',
    `pay_status`    TINYINT       DEFAULT 0 COMMENT '状态:0创建 1支付中 2成功 3失败 4退款',
    `trade_no`      VARCHAR(64)   DEFAULT NULL COMMENT '第三方交易号',
    `pay_time`      DATETIME      DEFAULT NULL COMMENT '支付时间',
    -- 统一基列
    `create_time`   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`     BIGINT        DEFAULT NULL,
    `update_by`     BIGINT        DEFAULT NULL,
    `deleted`       TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`       INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payment_no` (`payment_no`),
    KEY `idx_pay_bill_no` (`bill_no`),
    KEY `idx_pay_customer_no` (`customer_no`),
    KEY `idx_pay_company_code` (`company_code`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='支付单';

DROP TABLE IF EXISTS `t_ic_card`;
CREATE TABLE `t_ic_card` (
    `id`                 BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `card_no`            VARCHAR(64)   NOT NULL COMMENT '卡号',
    `customer_no`        VARCHAR(64)   NOT NULL COMMENT '用户编号',
    `company_code`       VARCHAR(64)   NOT NULL COMMENT '所属公司编码',
    `balance`            DECIMAL(12,2) DEFAULT 0 COMMENT '卡内余额',
    `total_recharge`     DECIMAL(12,2) DEFAULT 0 COMMENT '累计充值',
    `status`             TINYINT       DEFAULT 0 COMMENT '状态:0正常 1挂失 2注销',
    `last_recharge_time` DATETIME      DEFAULT NULL COMMENT '最近充值时间',
    -- 统一基列
    `create_time`        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`        DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`          BIGINT        DEFAULT NULL,
    `update_by`          BIGINT        DEFAULT NULL,
    `deleted`            TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`            INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_card_no` (`card_no`),
    KEY `idx_ic_customer_no` (`customer_no`),
    KEY `idx_ic_company_code` (`company_code`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='IC卡';

DROP TABLE IF EXISTS `t_ic_card_trans`;
CREATE TABLE `t_ic_card_trans` (
    `id`             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `card_no`        VARCHAR(64)   NOT NULL COMMENT '卡号',
    `trans_type`     VARCHAR(16)   NOT NULL COMMENT '类型:recharge充值 consume扣费',
    `amount`         DECIMAL(12,2) NOT NULL COMMENT '交易金额',
    `balance_before` DECIMAL(12,2) NOT NULL COMMENT '变动前余额',
    `balance_after`  DECIMAL(12,2) NOT NULL COMMENT '变动后余额',
    `operator_name`  VARCHAR(64)   DEFAULT NULL COMMENT '操作人',
    `remark`         VARCHAR(255)  DEFAULT NULL COMMENT '备注',
    -- 统一基列（D-P7：旧无 update_time/by——补 update_time+version，不造 by 列）
    `create_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `deleted`        TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`        INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    KEY `idx_ict_card_no` (`card_no`),
    KEY `idx_ict_create_time` (`create_time`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='IC卡资金流水';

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
    -- 统一基列
    `create_time`    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
    `create_by`      BIGINT        DEFAULT NULL,
    `update_by`      BIGINT        DEFAULT NULL,
    `deleted`        TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
    `version`        INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    PRIMARY KEY (`id`),
    KEY `idx_rc_batch_no` (`batch_no`),
    KEY `idx_rc_customer_no` (`customer_no`),
    KEY `idx_rc_company_code` (`company_code`),
    KEY `idx_rc_status` (`status`)
) ENGINE = InnoDB DEFAULT CHARSET=utf8mb4 COMMENT ='对账记录';

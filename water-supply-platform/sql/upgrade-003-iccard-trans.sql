USE `water_platform`;

DROP TABLE IF EXISTS `t_ic_card_trans`;
CREATE TABLE `t_ic_card_trans` (
    `id`             BIGINT        NOT NULL COMMENT '主键',
    `card_no`        VARCHAR(64)   NOT NULL COMMENT '卡号',
    `trans_type`     VARCHAR(16)   NOT NULL COMMENT '类型:recharge充值 consume扣费',
    `amount`         DECIMAL(12,2) NOT NULL COMMENT '交易金额',
    `balance_before` DECIMAL(12,2) NOT NULL COMMENT '变动前余额',
    `balance_after`  DECIMAL(12,2) NOT NULL COMMENT '变动后余额',
    `operator_name`  VARCHAR(64)   DEFAULT NULL COMMENT '操作人',
    `remark`         VARCHAR(255)  DEFAULT NULL COMMENT '备注',
    `create_time`    DATETIME      DEFAULT CURRENT_TIMESTAMP,
    `deleted`        TINYINT       DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_card_no` (`card_no`),
    KEY `idx_create_time` (`create_time`)
) ENGINE = InnoDB COMMENT ='IC卡资金流水';

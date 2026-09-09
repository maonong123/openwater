USE `water_platform`;

DROP TABLE IF EXISTS `t_water_price_tier`;
CREATE TABLE `t_water_price_tier` (
    `id`            BIGINT        NOT NULL COMMENT '主键',
    `tier_name`     VARCHAR(32)   NOT NULL COMMENT '档位名:第一档/第二档/第三档',
    `min_ton`       DECIMAL(10,2) NOT NULL COMMENT '起始水量(吨,含)',
    `max_ton`       DECIMAL(10,2) DEFAULT NULL COMMENT '截止水量(吨,不含),NULL=无上限',
    `price_per_ton` DECIMAL(10,4) NOT NULL COMMENT '每吨单价(元)',
    `company_code`  VARCHAR(64)   DEFAULT NULL COMMENT '适用公司编码,NULL=通用',
    `status`        TINYINT       DEFAULT 1 COMMENT '0停用 1启用',
    `create_time`   DATETIME      DEFAULT CURRENT_TIMESTAMP,
    `update_time`   DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `deleted`       TINYINT       DEFAULT 0,
    PRIMARY KEY (`id`),
    KEY `idx_company` (`company_code`)
) ENGINE = InnoDB COMMENT ='阶梯水价配置';

INSERT INTO `t_water_price_tier` (`id`, `tier_name`, `min_ton`, `max_ton`, `price_per_ton`, `company_code`, `status`) VALUES
(1, '第一档', 0,    180,   2.8000, NULL, 1),
(2, '第二档', 180,  260,   3.8000, NULL, 1),
(3, '第三档', 260,  NULL,  5.6000, NULL, 1);

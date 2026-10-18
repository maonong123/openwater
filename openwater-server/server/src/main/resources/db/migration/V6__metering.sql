-- V6__metering.sql —— Phase ② Step 2 module-metering 两表 DDL
-- 来源：业务列逐字转录自 water-supply-platform/sql/init.sql L98~121（t_meter_read_record）、
--       upgrade-002-price-tiers.sql（t_water_price_tier）。
-- D-M7：两表补 version INT 归一 MpBaseEntity 五件套（D-A1 同款）；
--       t_meter_read_record 保留旧 create_by/update_by（无自动填充）；t_water_price_tier 旧无 by 列不造列。
-- id 策略（V4 同款声明）：DDL 声明 AUTO_INCREMENT，实体 ASSIGN_ID 显式雪花携 id（自增休眠）。
-- uk_meter_natural 为旧源原名逐字保留（幂等三元组：customer_no+meter_no+read_time）；普通索引按规约前缀化 idx_mrr_/idx_mrt_。

-- 抄表记录（幂等唯一键=用户编号+表号+抄表时间三元组）
CREATE TABLE t_meter_read_record (
  id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  customer_no   VARCHAR(64)   NOT NULL COMMENT '用户编号',
  customer_name VARCHAR(64)   DEFAULT NULL COMMENT '用户名',
  company_code  VARCHAR(64)   NOT NULL COMMENT '所属公司编码',
  meter_no      VARCHAR(64)   NOT NULL COMMENT '表号',
  last_read     DECIMAL(12,2) DEFAULT 0 COMMENT '上次读数',
  current_read  DECIMAL(12,2) DEFAULT 0 COMMENT '本次读数',
  usage_amount  DECIMAL(12,2) DEFAULT 0 COMMENT '本期用量',
  read_time     DATETIME      DEFAULT NULL COMMENT '抄表时间',
  status        TINYINT       DEFAULT 0 COMMENT '状态:0待出账 1已出账 2异常',
  read_type     VARCHAR(16)   DEFAULT 'manual' COMMENT '方式:manual人工 auto自动 ic卡',
  -- 统一基列（D-M7；create_by/update_by 为 init.sql 原列，无自动填充）
  create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time   DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
  create_by     BIGINT        DEFAULT NULL,
  update_by     BIGINT        DEFAULT NULL,
  deleted       TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
  version       INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
  PRIMARY KEY (id),
  UNIQUE KEY uk_meter_natural (customer_no, meter_no, read_time),
  KEY idx_mrr_customer_no (customer_no),
  KEY idx_mrr_company_code (company_code),
  KEY idx_mrr_meter_no (meter_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='抄表记录';

-- 阶梯水价配置（区间 [min_ton,max_ton)，max NULL=无上限；company_code NULL=通用）
CREATE TABLE t_water_price_tier (
  id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  tier_name     VARCHAR(32)   NOT NULL COMMENT '档位名:第一档/第二档/第三档',
  min_ton       DECIMAL(10,2) NOT NULL COMMENT '起始水量(吨,含)',
  max_ton       DECIMAL(10,2) DEFAULT NULL COMMENT '截止水量(吨,不含),NULL=无上限',
  price_per_ton DECIMAL(10,4) NOT NULL COMMENT '每吨单价(元)',
  company_code  VARCHAR(64)   DEFAULT NULL COMMENT '适用公司编码,NULL=通用',
  status        TINYINT       DEFAULT 1 COMMENT '0停用 1启用',
  -- 统一基列（D-M7；旧表无 create_by/update_by → 不造列）
  create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time   DATETIME      NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
  deleted       TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
  version       INT           NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
  PRIMARY KEY (id),
  KEY idx_mrt_company (company_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='阶梯水价配置';

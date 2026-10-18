-- V4__asset.sql —— Phase ② Step 1 module-asset 资产域四表 DDL（方案A：忠实移植 + 基列归一）
-- 来源：业务列逐字转录自 water-supply-platform/sql/upgrade-005-customer.sql（t_customer）、
--       upgrade-006-meter-info.sql（t_meter_info、t_meter_change）、upgrade-008-customer-apply.sql（t_customer_apply）。
-- D-A1 决策：t_meter_change/t_customer_apply 旧无 update_time/version → 基列五件套加法补齐；
--       t_customer/t_meter_info 另保留旧 create_by/update_by（BIGINT NULL，无自动填充）。
-- 旧全库无 FOREIGN KEY → 沿用零外键，跨表仅业务键普通索引（索引名带表前缀：idx_mi_/idx_mc_/idx_ca_）。
-- 本文件只写不执行：由 Flyway 于应用启动时统一 apply（执行面归 Phase ② Step 1 Task 8 Gate）。

-- 客户档案（用水户）——参照智慧水务营收系统标配设计
CREATE TABLE t_customer (
  id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  customer_no     VARCHAR(32)  NOT NULL COMMENT '客户编号',
  customer_name   VARCHAR(64)  NOT NULL COMMENT '户名',
  phone           VARCHAR(20)  DEFAULT NULL COMMENT '联系电话',
  address         VARCHAR(200) DEFAULT NULL COMMENT '用水地址',
  customer_type   TINYINT      DEFAULT 1 COMMENT '客户类型:1居民 2单位',
  water_use_type  TINYINT      DEFAULT 1 COMMENT '用水性质:1居民生活 2非居民 3特种',
  company_code    VARCHAR(32)  DEFAULT NULL COMMENT '所属供水公司',
  status          TINYINT      DEFAULT 0 COMMENT '状态:0正常 1暂停 2销户',
  remark          VARCHAR(255) DEFAULT NULL COMMENT '备注',
  -- 统一基列（D-A1；create_by/update_by 为 upgrade-005 原列）
  create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time     DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
  create_by       BIGINT       DEFAULT NULL,
  update_by       BIGINT       DEFAULT NULL,
  deleted         TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
  version         INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
  PRIMARY KEY (id),
  UNIQUE KEY uk_customer_no (customer_no),
  KEY idx_customer_name (customer_name),
  KEY idx_company_code (company_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='客户档案';

-- 水表档案（表务全生命周期：入库→装表→(停用/故障)→拆除→报废）
CREATE TABLE t_meter_info (
  id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  meter_no        VARCHAR(64)  NOT NULL COMMENT '表号',
  meter_model     VARCHAR(64)  DEFAULT NULL COMMENT '型号',
  manufacturer    VARCHAR(64)  DEFAULT NULL COMMENT '厂商',
  caliber         VARCHAR(16)  DEFAULT NULL COMMENT '口径(DN15/DN20/DN25...)',
  install_date    DATE         DEFAULT NULL COMMENT '安装日期',
  install_address VARCHAR(200) DEFAULT NULL COMMENT '安装位置',
  customer_no     VARCHAR(32)  DEFAULT NULL COMMENT '所属客户编号',
  company_code    VARCHAR(32)  DEFAULT NULL COMMENT '所属供水公司',
  status          TINYINT      DEFAULT 0 COMMENT '状态:0在用 1停用 2故障 3已拆除 4已报废',
  remark          VARCHAR(255) DEFAULT NULL COMMENT '备注',
  -- 统一基列（D-A1；create_by/update_by 为 upgrade-006 原列）
  create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time     DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
  create_by       BIGINT       DEFAULT NULL,
  update_by       BIGINT       DEFAULT NULL,
  deleted         TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
  version         INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
  PRIMARY KEY (id),
  UNIQUE KEY uk_meter_no (meter_no),
  KEY idx_mi_customer_no (customer_no),
  KEY idx_mi_company_code (company_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='水表档案';

-- 表务流转记录（换表/维修/拆表留痕）——upgrade-006 meter_change 段逐字转录后追加 D-A1 基列
CREATE TABLE t_meter_change (
  id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  old_meter_no VARCHAR(64)  DEFAULT NULL COMMENT '原表号',
  new_meter_no VARCHAR(64)  DEFAULT NULL COMMENT '新表号',
  customer_no  VARCHAR(32)  DEFAULT NULL COMMENT '客户编号',
  company_code VARCHAR(32)  DEFAULT NULL COMMENT '公司编码',
  change_type  TINYINT      NOT NULL COMMENT '类型:1换表 2维修 3拆表',
  reason       VARCHAR(255) DEFAULT NULL COMMENT '原因',
  operator     VARCHAR(64)  DEFAULT NULL COMMENT '经办人',
  -- 统一基列（D-A1：update_time/version 为加法补齐）
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time  DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
  deleted      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
  version      INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
  PRIMARY KEY (id),
  KEY idx_mc_customer_no (customer_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='表务流转记录';

-- 客户档案变更申请（过户/销户审批流）——upgrade-008 逐字转录后追加 D-A1 基列
CREATE TABLE t_customer_apply (
  id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  apply_no     VARCHAR(32)  NOT NULL COMMENT '申请单号',
  customer_id  BIGINT       NOT NULL COMMENT '客户ID',
  customer_no  VARCHAR(32)  NOT NULL COMMENT '客户编号',
  apply_type   TINYINT      NOT NULL COMMENT '类型:1过户 2销户',
  old_owner    VARCHAR(64)  DEFAULT NULL COMMENT '原户名',
  new_owner    VARCHAR(64)  DEFAULT NULL COMMENT '新户名(过户)',
  new_phone    VARCHAR(20)  DEFAULT NULL COMMENT '新联系电话(过户)',
  reason       VARCHAR(255) DEFAULT NULL COMMENT '申请原因',
  status       TINYINT      DEFAULT 0 COMMENT '状态:0待审核 1已通过 2已驳回',
  applicant    VARCHAR(64)  DEFAULT NULL COMMENT '申请人',
  auditor      VARCHAR(64)  DEFAULT NULL COMMENT '审核人',
  audit_remark VARCHAR(255) DEFAULT NULL COMMENT '审核意见',
  audit_time   DATETIME     DEFAULT NULL COMMENT '审核时间',
  -- 统一基列（D-A1：update_time/version 为加法补齐）
  create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time  DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(修改自动前移)',
  deleted      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0/1',
  version      INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
  PRIMARY KEY (id),
  UNIQUE KEY uk_apply_no (apply_no),
  KEY idx_ca_customer_no (customer_no),
  KEY idx_ca_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='客户档案变更申请';

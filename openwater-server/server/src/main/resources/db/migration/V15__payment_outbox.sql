-- V15__payment_outbox.sql
-- 资金链本地 outbox（Phase ③ B3）：支付回调落账的最终一致补偿。
-- id 策略：ASSIGN_ID 显式雪花（基列惯例，AUTO_INCREMENT 休眠）——同 V4 声明式。
CREATE TABLE t_payment_outbox (
  id BIGINT NOT NULL COMMENT '主键（雪花显式）',
  event_type VARCHAR(32) NOT NULL COMMENT '事件类型：BILL_SETTLE',
  business_no VARCHAR(64) NOT NULL COMMENT '业务单号（payment_no）',
  payload VARCHAR(1024) NOT NULL COMMENT '补偿载荷 JSON（billNo+paidAmount）',
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待补偿 1已确认 2补偿中',
  retry_count INT NOT NULL DEFAULT 0,
  next_retry_time DATETIME NULL,
  last_error VARCHAR(512) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_pob_event_biz (event_type, business_no),
  KEY idx_pob_status_retry (status, next_retry_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='支付落账 outbox（本地消息表）';

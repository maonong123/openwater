USE `water_platform`;
-- 催缴演示数据：一笔逾期账单（2026-06-01出账，未缴）
INSERT INTO `t_bill` (`id`, `bill_no`, `customer_no`, `customer_name`, `company_code`, `bill_month`, `usage_amount`, `water_fee`, `sewage_fee`, `extra_fee`, `total_amount`, `paid_amount`, `status`, `generate_time`, `create_time`, `update_time`, `deleted`) VALUES
(900000000000002001, 'BILL-URGE-DEMO-001', 'CUST-002', '李四', 'SEC001', '2026-05-01', 80.00, 200.00, 0.00, 0.00, 200.00, 0.00, 0, '2026-06-01 00:00:00', '2026-06-01 00:00:00', '2026-06-01 00:00:00', 0);

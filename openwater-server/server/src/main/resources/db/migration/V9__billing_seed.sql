-- =============================================================
-- V9: 账单模块种子（module-billing）
-- 菜单 11 行（47xx 段，列序照 V5/V7）：4700 DIR 账单管理 + 4710 账单 MENU(6 BUTTON) + 4720 催缴 MENU(2 BUTTON)
-- role_menu：admin 2001 全授 11 对；operator 2002 零授（403 负检查样本）
-- 逾期演示账单 1 行（demo-bill-overdue.sql 逐字，D-B8）
-- 本文件只写，由 Flyway 启动 apply
-- =============================================================
INSERT INTO t_sys_menu (id,parent_id,name,path,component,icon,sort,menu_type,perm) VALUES
 (4700, 0, '账单管理', '/billing', NULL, 'money', 40, 1, NULL),
 (4710, 4700, '账单查询', '/billing/bill', 'billing/bill/index', 'tickets', 1, 2, NULL),
 (4711, 4710, '生成账单', NULL, NULL, NULL, 1, 3, 'billing:bill:generate'),
 (4712, 4710, '批量生成', NULL, NULL, NULL, 2, 3, 'billing:bill:generate-batch'),
 (4713, 4710, '账单核销', NULL, NULL, NULL, 3, 3, 'billing:bill:settle'),
 (4714, 4710, '账单回滚', NULL, NULL, NULL, 4, 3, 'billing:bill:rollback'),
 (4715, 4710, '账单列表', NULL, NULL, NULL, 5, 3, 'billing:bill:query'),
 (4716, 4710, '账单导出', NULL, NULL, NULL, 6, 3, 'billing:bill:export'),
 (4720, 4700, '催缴管理', '/billing/urge', 'billing/urge/index', 'bell', 2, 2, NULL),
 (4721, 4720, '催缴查询', NULL, NULL, NULL, 1, 3, 'billing:urge:query'),
 (4722, 4720, '催缴导出', NULL, NULL, NULL, 2, 3, 'billing:urge:export');

INSERT INTO t_sys_role_menu (role_id, menu_id) VALUES
 (2001, 4700), (2001, 4710), (2001, 4711), (2001, 4712), (2001, 4713),
 (2001, 4714), (2001, 4715), (2001, 4716), (2001, 4720), (2001, 4721),
 (2001, 4722);

-- 催缴演示数据：一笔逾期账单（2026-06-01出账，未缴）
INSERT INTO `t_bill` (`id`, `bill_no`, `customer_no`, `customer_name`, `company_code`, `bill_month`, `usage_amount`, `water_fee`, `sewage_fee`, `extra_fee`, `total_amount`, `paid_amount`, `status`, `generate_time`, `create_time`, `update_time`, `deleted`, `version`) VALUES
(900000000000002001, 'BILL-URGE-DEMO-001', 'CUST-002', '李四', 'SEC001', '2026-05-01', 80.00, 200.00, 0.00, 0.00, 200.00, 0.00, 0, '2026-06-01 00:00:00', '2026-06-01 00:00:00', '2026-06-01 00:00:00', 0, 0);

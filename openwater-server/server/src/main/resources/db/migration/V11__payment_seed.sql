-- =============================================================
-- V11: 收费支付模块种子（module-payment）
-- 菜单 17 行（48xx 段，列序照 V5/V7/V9）：4800 DIR 收费支付 + 4810 支付管理(4 BUTTON)
--   + 4820 IC卡管理(7 BUTTON) + 4830 对账管理(2 BUTTON)；13 权限码=spec §5 矩阵
-- role_menu：admin 2001 全授 17 对；operator 2002 零授（403 负检查样本）
-- 本文件只写，由 Flyway 启动 apply
-- =============================================================
INSERT INTO t_sys_menu (id,parent_id,name,path,component,icon,sort,menu_type,perm) VALUES
 (4800, 0, '收费支付', '/payment', NULL, 'wallet', 50, 1, NULL),
 (4810, 4800, '支付管理', '/payment/pay', 'payment/pay/index', 'credit-card', 1, 2, NULL),
 (4811, 4810, '创建支付单', NULL, NULL, NULL, 1, 3, 'payment:pay:create'),
 (4812, 4810, '支付成功回调', NULL, NULL, NULL, 2, 3, 'payment:pay:success'),
 (4813, 4810, '退款', NULL, NULL, NULL, 3, 3, 'payment:pay:refund'),
 (4814, 4810, '支付单查询', NULL, NULL, NULL, 4, 3, 'payment:pay:query'),
 (4820, 4800, 'IC卡管理', '/payment/iccard', 'payment/iccard/index', 'bank-card', 2, 2, NULL),
 (4821, 4820, '开卡', NULL, NULL, NULL, 1, 3, 'iccard:card:open'),
 (4822, 4820, '充值', NULL, NULL, NULL, 2, 3, 'iccard:card:recharge'),
 (4823, 4820, '扣费', NULL, NULL, NULL, 3, 3, 'iccard:card:consume'),
 (4824, 4820, '挂失', NULL, NULL, NULL, 4, 3, 'iccard:card:loss'),
 (4825, 4820, '卡片查询', NULL, NULL, NULL, 5, 3, 'iccard:card:query'),
 (4826, 4820, '流水查询', NULL, NULL, NULL, 6, 3, 'iccard:trans:query'),
 (4827, 4820, '流水导出', NULL, NULL, NULL, 7, 3, 'iccard:trans:export'),
 (4830, 4800, '对账管理', '/payment/reconcile', 'payment/reconcile/index', 'finished', 3, 2, NULL),
 (4831, 4830, '执行对账', NULL, NULL, NULL, 1, 3, 'reconcile:run:execute'),
 (4832, 4830, '对账查询', NULL, NULL, NULL, 2, 3, 'reconcile:record:query');

INSERT INTO t_sys_role_menu (role_id, menu_id) VALUES
 (2001, 4800), (2001, 4810), (2001, 4811), (2001, 4812), (2001, 4813),
 (2001, 4814), (2001, 4820), (2001, 4821), (2001, 4822), (2001, 4823),
 (2001, 4824), (2001, 4825), (2001, 4826), (2001, 4827), (2001, 4830),
 (2001, 4831), (2001, 4832);

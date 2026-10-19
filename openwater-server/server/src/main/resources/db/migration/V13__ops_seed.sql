-- =============================================================
-- V13: 运营模块种子（module-ops + module-report）
-- 菜单 42 行（50xx 段，列序照 V11）：5000 DIR 运营中心 + 六 MENU（5010 报警中心/5020 工单管理/
--   5030 巡检管理/5040 通知公告/5050 统计报表/5060 驾驶舱）+ 35 BUTTON（=35 权限码逐端点一码）
-- role_menu：admin 2001 全授 42 对；operator 2002 零授（403 负检查样本）
-- 通知公告演示 2 行（upgrade-006 L67~69 逐字，D-O9）
-- 本文件只写，由 Flyway 启动 apply
-- =============================================================
INSERT INTO t_sys_menu (id,parent_id,name,path,component,icon,sort,menu_type,perm) VALUES
 (5000, 0, '运营中心', '/ops', NULL, 'operation', 60, 1, NULL),
 (5010, 5000, '报警中心', '/ops/alarm', 'ops/alarm/index', 'warning', 1, 2, NULL),
 (5011, 5010, '报警查询', NULL, NULL, NULL, 1, 3, 'ops:alarm:page'),
 (5012, 5010, '报警统计', NULL, NULL, NULL, 2, 3, 'ops:alarm:stats'),
 (5013, 5010, '时效分析', NULL, NULL, NULL, 3, 3, 'ops:alarm:timeliness'),
 (5014, 5010, '报警导出', NULL, NULL, NULL, 4, 3, 'ops:alarm:export'),
 (5015, 5010, '手动扫描', NULL, NULL, NULL, 5, 3, 'ops:alarm:scan'),
 (5016, 5010, '处理报警', NULL, NULL, NULL, 6, 3, 'ops:alarm:handle'),
 (5020, 5000, '工单管理', '/ops/workorder', 'ops/workorder/index', 'suitcase', 2, 2, NULL),
 (5021, 5020, '工单查询', NULL, NULL, NULL, 1, 3, 'ops:workorder:page'),
 (5022, 5020, '工单导出', NULL, NULL, NULL, 2, 3, 'ops:workorder:export'),
 (5023, 5020, '创建工单', NULL, NULL, NULL, 3, 3, 'ops:workorder:create'),
 (5024, 5020, '工单派单', NULL, NULL, NULL, 4, 3, 'ops:workorder:dispatch'),
 (5025, 5020, '工单完成', NULL, NULL, NULL, 5, 3, 'ops:workorder:finish'),
 (5026, 5020, '工单统计', NULL, NULL, NULL, 6, 3, 'ops:workorder:stats'),
 (5027, 5020, '工单时效', NULL, NULL, NULL, 7, 3, 'ops:workorder:timeliness'),
 (5028, 5020, '完成趋势', NULL, NULL, NULL, 8, 3, 'ops:workorder:trend'),
 (5030, 5000, '巡检管理', '/ops/inspection', 'ops/inspection/index', 'location', 3, 2, NULL),
 (5031, 5030, '巡检查询', NULL, NULL, NULL, 1, 3, 'ops:inspection:page'),
 (5032, 5030, '创建巡检', NULL, NULL, NULL, 2, 3, 'ops:inspection:create'),
 (5033, 5030, '巡检完成', NULL, NULL, NULL, 3, 3, 'ops:inspection:finish'),
 (5034, 5030, '异常上报', NULL, NULL, NULL, 4, 3, 'ops:inspection:report-abnormal'),
 (5035, 5030, '巡检统计', NULL, NULL, NULL, 5, 3, 'ops:inspection:stats'),
 (5036, 5030, '巡检趋势', NULL, NULL, NULL, 6, 3, 'ops:inspection:trend'),
 (5037, 5030, '巡检导出', NULL, NULL, NULL, 7, 3, 'ops:inspection:export'),
 (5040, 5000, '通知公告', '/ops/notice', 'ops/notice/index', 'chat-dot-round', 4, 2, NULL),
 (5041, 5040, '公告查询', NULL, NULL, NULL, 1, 3, 'ops:notice:latest'),
 (5042, 5040, '公告发布', NULL, NULL, NULL, 2, 3, 'ops:notice:save'),
 (5043, 5040, '公告删除', NULL, NULL, NULL, 3, 3, 'ops:notice:delete'),
 (5050, 5000, '统计报表', '/report/report', 'report/report/index', 'data-analysis', 5, 2, NULL),
 (5051, 5050, '月度报表', NULL, NULL, NULL, 1, 3, 'report:report:monthly'),
 (5052, 5050, '报表导出', NULL, NULL, NULL, 2, 3, 'report:report:monthly-export'),
 (5053, 5050, '水量平衡', NULL, NULL, NULL, 3, 3, 'report:report:dma-balance'),
 (5054, 5050, '工单报表', NULL, NULL, NULL, 4, 3, 'report:report:workorder'),
 (5060, 5000, '驾驶舱', '/report/dashboard', 'report/dashboard/index', 'monitor', 6, 2, NULL),
 (5061, 5060, '核心统计', NULL, NULL, NULL, 1, 3, 'report:dashboard:stats'),
 (5062, 5060, '近期账单', NULL, NULL, NULL, 2, 3, 'report:dashboard:recent-bills'),
 (5063, 5060, '近期支付', NULL, NULL, NULL, 3, 3, 'report:dashboard:recent-payments'),
 (5064, 5060, '七日趋势', NULL, NULL, NULL, 4, 3, 'report:dashboard:trend'),
 (5065, 5060, '账单分布', NULL, NULL, NULL, 5, 3, 'report:dashboard:bill-status'),
 (5066, 5060, '公司用水', NULL, NULL, NULL, 6, 3, 'report:dashboard:company-usage'),
 (5067, 5060, '产销差率', NULL, NULL, NULL, 7, 3, 'report:dashboard:nrw');

INSERT INTO t_sys_role_menu (role_id, menu_id) VALUES
 (2001, 5000), (2001, 5010), (2001, 5011), (2001, 5012), (2001, 5013),
 (2001, 5014), (2001, 5015), (2001, 5016), (2001, 5020), (2001, 5021),
 (2001, 5022), (2001, 5023), (2001, 5024), (2001, 5025), (2001, 5026),
 (2001, 5027), (2001, 5028), (2001, 5030), (2001, 5031), (2001, 5032),
 (2001, 5033), (2001, 5034), (2001, 5035), (2001, 5036), (2001, 5037),
 (2001, 5040), (2001, 5041), (2001, 5042), (2001, 5043), (2001, 5050),
 (2001, 5051), (2001, 5052), (2001, 5053), (2001, 5054), (2001, 5060),
 (2001, 5061), (2001, 5062), (2001, 5063), (2001, 5064), (2001, 5065),
 (2001, 5066), (2001, 5067);

-- 通知公告演示（upgrade-006 L67~69 逐字）
INSERT IGNORE INTO `t_notice` (`id`, `title`, `content`, `notice_type`, `publisher`, `create_time`, `deleted`, `version`) VALUES
(70000000000000301, '平台上线通知', '水务数据资源整合平台已上线运行，请各公司及时核对客户档案与水表台账。', 0, 'admin', NOW(), 0, 0),
(70000000000000302, '欠费催缴提醒', '请各公司营销人员每周核对欠费催缴列表，对逾期超过 60 天的用户开展电话催缴。', 1, 'admin', NOW(), 0, 0);

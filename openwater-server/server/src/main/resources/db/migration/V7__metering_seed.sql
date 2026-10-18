-- V7__metering_seed.sql —— Phase ② Step 2 仪表计量菜单/权限树种子 + 阶梯水价种子（D-M5）
-- 行结构照 V5__asset_menu_seed.sql 列序：(id,parent_id,name,path,component,icon,sort,menu_type,perm)。
-- 13 行 = 4600 仪表计量(DIR) + 4610 抄表管理(MENU) + 4620 水价管理(MENU) + 10 BUTTON(4611~4617 meter:*/4621~4623 price:*)；
-- perm 码 metering: 前缀，与 spec §5 端点矩阵逐点一致；MENU/DIR 行 perm=NULL。
-- 授权：admin(2001) 全授 13 行；operator(2002) 不授（403 负检查样本）。
-- 阶梯价 3 行 upgrade-002 逐字（显式 id，AUTO_INCREMENT 休眠语义）。

INSERT INTO t_sys_menu (id,parent_id,name,path,component,icon,sort,menu_type,perm) VALUES
 (4600,0,'仪表计量','/metering',NULL,'odometer',30,1,NULL),
 (4610,4600,'抄表管理','/metering/meter','metering/meter/index','read',1,2,NULL),
 (4611,4610,'提交抄表',NULL,NULL,NULL,1,3,'metering:meter:submit'),
 (4612,4610,'抄表查询',NULL,NULL,NULL,2,3,'metering:meter:query'),
 (4613,4610,'异常标记',NULL,NULL,NULL,3,3,'metering:meter:mark-normal'),
 (4614,4610,'异常角标',NULL,NULL,NULL,4,3,'metering:meter:anomaly-count'),
 (4615,4610,'抄表导出',NULL,NULL,NULL,5,3,'metering:meter:export'),
 (4616,4610,'抄表导入',NULL,NULL,NULL,6,3,'metering:meter:import'),
 (4617,4610,'导入模板',NULL,NULL,NULL,7,3,'metering:meter:template'),
 (4620,4600,'水价管理','/metering/price-tier','metering/price-tier/index','price-tag',2,2,NULL),
 (4621,4620,'水价查询',NULL,NULL,NULL,1,3,'metering:price:list'),
 (4622,4620,'水价保存',NULL,NULL,NULL,2,3,'metering:price:save'),
 (4623,4620,'水价删除',NULL,NULL,NULL,3,3,'metering:price:delete');

-- 角色-菜单：role 2001(admin) × 13 行；operator(2002) 零授
INSERT INTO t_sys_role_menu (role_id,menu_id) VALUES
 (2001,4600),(2001,4610),(2001,4611),(2001,4612),(2001,4613),(2001,4614),(2001,4615),(2001,4616),(2001,4617),
 (2001,4620),(2001,4621),(2001,4622),(2001,4623);

-- 阶梯水价种子（upgrade-002-price-tiers.sql 逐字；第三档 max NULL=无上限）
INSERT INTO t_water_price_tier (id, tier_name, min_ton, max_ton, price_per_ton, company_code, status) VALUES
(1, '第一档', 0,   180,  2.8000, NULL, 1),
(2, '第二档', 180, 260,  3.8000, NULL, 1),
(3, '第三档', 260, NULL, 5.6000, NULL, 1);
